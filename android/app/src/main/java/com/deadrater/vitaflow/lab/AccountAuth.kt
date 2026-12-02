package com.deadrater.vitaflow.lab

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class AccessAccount(val userId:String,val email:String,val status:String,val admin:Boolean)
internal data class AuthView(val account:AccessAccount?=null,val checking:Boolean=false,val error:String?=null,val hasSession:Boolean=false,val offline:Boolean=false)
internal data class CachedApproval(val account:AccessAccount,val checkedAt:Long)
internal const val OFFLINE_APPROVAL_MS=24L*60*60*1000
internal fun usableApproval(cache:CachedApproval?,subject:String?,now:Long):AccessAccount? = cache?.takeIf{subject!=null&&it.account.userId==subject&&it.account.status=="approved"&&now-it.checkedAt in 0..OFFLINE_APPROVAL_MS}?.account?.copy(admin=false)
private data class AuthTokens(val access:String,val refresh:String,val expires:Long)
private data class PendingLogin(val verifier:String,val created:Long)
private class AuthHttpError(val code:Int,val serverCode:String?=null):Exception("Auth HTTP $code")
private class SessionExpired:Exception("Session expired")
private fun b64(data:ByteArray)=Base64.encodeToString(data,Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
private fun sha256(value:String)=b64(MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)))
private fun randomVerifier()=b64(ByteArray(48).also{SecureRandom().nextBytes(it)})

private object SecretStore {
    private const val alias="vitaflow_account_v1"
    @Synchronized private fun key():SecretKey {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (ks.getKey(alias,null) as? SecretKey)?.let{return it}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    private fun prefs(c:Context)=c.getSharedPreferences("vitaflow_auth",Context.MODE_PRIVATE)
    fun put(c:Context,name:String,value:String){
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,key())}
        val data=b64(cipher.iv)+"."+b64(cipher.doFinal(value.toByteArray(Charsets.UTF_8)))
        check(prefs(c).edit().putString(name,data).commit()){"Cannot persist session"}
    }
    fun get(c:Context,name:String):String? {
        val value=prefs(c).getString(name,null) ?: return null
        return try{
            val parts=value.split('.')
            val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{
                init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,Base64.decode(parts[0],Base64.URL_SAFE)))
            }
            String(cipher.doFinal(Base64.decode(parts[1],Base64.URL_SAFE)),Charsets.UTF_8)
        }catch(_:Exception){remove(c,name);null}
    }
    fun remove(c:Context,name:String){prefs(c).edit().remove(name).commit()}
}

internal object AccountAuth {
    const val REDIRECT="com.deadrater.vitaflow.lab://auth/callback"
    val configured get()=BuildConfig.SUPABASE_URL.isNotBlank()&&BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()
    private val gson=Gson()
    private val mutex=Mutex()
    private val mutable=MutableStateFlow(AuthView(checking=true))
    val state=mutable.asStateFlow()
    // Only a previously server-approved account may use bounded offline access.
    fun owner():String=state.value.account?.takeIf{it.status=="approved"}?.userId ?: error("No approved account")

    private fun request(path:String, body:JsonObject?=null, bearer:String?=null):JsonElement {
        check(configured){"Supabase not configured"}
        val conn=URL(BuildConfig.SUPABASE_URL+path).openConnection() as HttpURLConnection
        try{
            conn.instanceFollowRedirects=false
            conn.connectTimeout=15000;conn.readTimeout=15000
            conn.setRequestProperty("apikey",BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            if(bearer!=null)conn.setRequestProperty("Authorization","Bearer $bearer")
            conn.setRequestProperty("Accept","application/json")
            if(body!=null){
                conn.requestMethod="POST";conn.doOutput=true
                conn.setRequestProperty("Content-Type","application/json")
                conn.outputStream.use{it.write(gson.toJson(body).toByteArray(Charsets.UTF_8))}
            }
            val code=conn.responseCode
            if(code !in 200..299){
                val serverCode=runCatching{conn.errorStream?.bufferedReader()?.use{it.readText().take(8192)}?.let{JsonParser.parseString(it).asJsonObject.get("error_code")?.asString}}.getOrNull()
                throw AuthHttpError(code,serverCode)
            }
            val text=conn.inputStream.bufferedReader().use{it.readText()}
            return if(text.isBlank())JsonObject() else JsonParser.parseString(text)
        }finally{conn.disconnect()}
    }
    private fun json(vararg values:Pair<String,String>)=JsonObject().apply{values.forEach{(k,v)->addProperty(k,v)}}
    private fun parseTokens(r:JsonObject):AuthTokens{
        val expires=r.get("expires_at")?.asLong ?: (System.currentTimeMillis()/1000+r.get("expires_in").asLong)
        return AuthTokens(r.get("access_token").asString,r.get("refresh_token").asString,expires)
    }
    private fun load(c:Context)=SecretStore.get(c,"tokens")?.let{gson.fromJson(it,AuthTokens::class.java)}
    private fun store(c:Context,t:AuthTokens){SecretStore.put(c,"tokens",gson.toJson(t))}
    private fun refresh(c:Context,t:AuthTokens):AuthTokens {
        val fresh=try{parseTokens(request("/auth/v1/token?grant_type=refresh_token",json("refresh_token" to t.refresh)).asJsonObject)}
        catch(e:AuthHttpError){
            if(e.code==401 || e.serverCode in setOf("refresh_token_not_found","refresh_token_already_used","session_not_found","session_expired","user_not_found","user_banned"))throw SessionExpired()
            throw e
        }
        store(c,fresh);return fresh
    }
    private fun valid(c:Context):AuthTokens {
        val t=load(c) ?: error("Sign in required")
        return if(t.expires<=System.currentTimeMillis()/1000+60)refresh(c,t) else t
    }
    private fun parseAccount(o:JsonObject):AccessAccount {
        val id=UUID.fromString(o.get("user_id").asString).toString()
        val status=o.get("status").asString
        require(status in listOf("approved","pending","revoked"))
        return AccessAccount(id,o.get("email").asString,status,o.get("is_admin").asBoolean && status=="approved")
    }
    private fun access(c:Context):AccessAccount{
        var t=valid(c)
        val r=try{request("/rest/v1/rpc/vitaflow_access_status",JsonObject(),t.access)}
        catch(e:AuthHttpError){if(e.code!=401)throw e;t=refresh(c,t);request("/rest/v1/rpc/vitaflow_access_status",JsonObject(),t.access)}
        return parseAccount(r.asJsonObject)
    }
    val nativeConfigured get()=configured&&BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()
    private fun subject(t:AuthTokens?):String?=runCatching{
        val payload=t!!.access.split('.')[1]
        UUID.fromString(JsonParser.parseString(String(Base64.decode(payload,Base64.URL_SAFE),Charsets.UTF_8)).asJsonObject.get("sub").asString).toString()
    }.getOrNull()
    private fun rememberApproval(c:Context,a:AccessAccount){
        if(a.status=="approved")SecretStore.put(c,"approval",gson.toJson(CachedApproval(a,System.currentTimeMillis())))
        else SecretStore.remove(c,"approval")
    }
    private fun accepted(c:Context,a:AccessAccount){
        rememberApproval(c,a)
        mutable.value=AuthView(account=a,hasSession=true)
    }
    private fun onCheckFailure(c:Context,e:Exception){
        if(e is SessionExpired){
            SecretStore.remove(c,"tokens");SecretStore.remove(c,"approval")
            mutable.value=AuthView(error=e.message)
            return
        }
        val t=load(c)
        val transient=(e is java.io.IOException && e !is javax.net.ssl.SSLException)||(e is AuthHttpError && (e.code==429||e.code in 500..599))
        val cached=if(transient) runCatching{SecretStore.get(c,"approval")?.let{gson.fromJson(it,CachedApproval::class.java)}}.getOrNull() else null
        if(!transient)SecretStore.remove(c,"approval")
        val offline=usableApproval(cached,subject(t),System.currentTimeMillis())
        mutable.value=AuthView(account=offline,hasSession=t!=null,offline=offline!=null,error=e.message ?: e.javaClass.simpleName)
    }
    suspend fun signInGoogle(c:Context,idToken:String,nonce:String)=withContext(Dispatchers.IO){mutex.withLock{
        check(nativeConfigured){"Google sign-in not configured"}
        mutable.value=AuthView(checking=true)
        SecretStore.remove(c,"approval")
        SecretStore.remove(c,"pending")
        try{
            val t=parseTokens(request("/auth/v1/token?grant_type=id_token",json("provider" to "google","id_token" to idToken,"nonce" to nonce)).asJsonObject)
            store(c,t)
            accepted(c,access(c))
        }catch(e:CancellationException){throw e}
        catch(e:Exception){onCheckFailure(c,e)}
    }}
    suspend fun begin(c:Context):Uri=withContext(Dispatchers.IO){mutex.withLock{
        check(configured){"Supabase not configured"}
        val verifier=randomVerifier()
        SecretStore.put(c,"pending",gson.toJson(PendingLogin(verifier,System.currentTimeMillis())))
        Uri.parse(BuildConfig.SUPABASE_URL+"/auth/v1/authorize").buildUpon()
            .appendQueryParameter("provider","google").appendQueryParameter("redirect_to",REDIRECT)
            .appendQueryParameter("code_challenge",sha256(verifier)).appendQueryParameter("code_challenge_method","s256")
            .appendQueryParameter("prompt","select_account").build()
    }}
    suspend fun callback(c:Context,uri:Uri)=withContext(Dispatchers.IO){mutex.withLock{
        if(uri.scheme!="com.deadrater.vitaflow.lab"||uri.host!="auth"||uri.path!="/callback")return@withLock
        val pending=SecretStore.get(c,"pending")?.let{gson.fromJson(it,PendingLogin::class.java)} ?: return@withLock
        SecretStore.remove(c,"pending")
        mutable.value=AuthView(checking=true)
        try{
            check(System.currentTimeMillis()-pending.created in 0..600000L){"Login expired"}
            val code=uri.getQueryParameter("code")?.takeIf{it.isNotBlank()} ?: error("Google sign-in cancelled or failed")
            val t=parseTokens(request("/auth/v1/token?grant_type=pkce",json("auth_code" to code,"code_verifier" to pending.verifier)).asJsonObject)
            store(c,t)
            accepted(c,access(c))
        }catch(e:CancellationException){throw e}
        catch(e:Exception){mutable.value=AuthView(error=e.message ?: e.javaClass.simpleName)}
    }}
    suspend fun check(c:Context)=withContext(Dispatchers.IO){mutex.withLock{
        if(!configured){mutable.value=AuthView();return@withLock}
        if(load(c)==null){SecretStore.remove(c,"approval");mutable.value=AuthView();return@withLock}
        if(mutable.value.account==null)mutable.value=AuthView(checking=true,hasSession=true)
        try{
            accepted(c,access(c))
        }catch(e:CancellationException){throw e}
        catch(e:Exception){onCheckFailure(c,e)}
    }}
    suspend fun logout(c:Context)=withContext(Dispatchers.IO){mutex.withLock{
        val token=load(c)?.access
        SecretStore.remove(c,"tokens");SecretStore.remove(c,"pending");SecretStore.remove(c,"approval")
        mutable.value=AuthView()
        if(token!=null)runCatching{request("/auth/v1/logout?scope=local",JsonObject(),token)}
        Unit
    }}
    suspend fun list(c:Context):List<AccessAccount> = withContext(Dispatchers.IO){mutex.withLock{
        check(state.value.account?.admin==true){"Administrator required"}
        val r=request("/rest/v1/rpc/vitaflow_admin_list",JsonObject(),valid(c).access)
        r.asJsonArray.map{parseAccount(it.asJsonObject)}
    }}
    suspend fun set(c:Context,id:String,status:String)=withContext(Dispatchers.IO){mutex.withLock{
        check(state.value.account?.admin==true){"Administrator required"}
        require(status in listOf("approved","revoked","pending"))
        request("/rest/v1/rpc/vitaflow_admin_set",json("target_id" to UUID.fromString(id).toString(),"new_status" to status),valid(c).access)
        Unit
    }}
}
