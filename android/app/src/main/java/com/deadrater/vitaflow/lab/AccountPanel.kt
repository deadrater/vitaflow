package com.deadrater.vitaflow.lab

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawingPadding
import java.security.SecureRandom
import java.security.MessageDigest
import android.util.Base64
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private suspend fun nativeGoogle(context:Context){
    val raw=Base64.encodeToString(ByteArray(32).also{SecureRandom().nextBytes(it)},Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    val hash=MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8)).joinToString(""){ "%02x".format(it.toInt() and 255) }
    val option=GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).setNonce(hash).build()
    val result=CredentialManager.create(context).getCredential(context=context,request=GetCredentialRequest.Builder().addCredentialOption(option).build())
    val credential=result.credential
    check(credential is CustomCredential && credential.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL){"Unexpected Google credential"}
    val token=GoogleIdTokenCredential.createFrom(credential.data).idToken
    AccountAuth.signInGoogle(context.applicationContext,token,raw)
}

private suspend fun signOut(context:Context){
    AccountAuth.logout(context)
    try{CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())}
    catch(e:CancellationException){throw e}
    catch(_:Exception){}
}

@Composable
private fun AuthEmblem(){
    var shown by remember{mutableStateOf(false)}
    LaunchedEffect(Unit){shown=true}
    val draw by animateFloatAsState(if(shown)1f else 0f,tween(1100,easing=FastOutSlowInEasing),label="brand ring")
    val mint=MaterialTheme.colorScheme.primary
    Box(Modifier.size(176.dp),contentAlignment=Alignment.Center){
        Canvas(Modifier.fillMaxSize()){
            drawCircle(Brush.radialGradient(listOf(mint.copy(alpha=.20f),Color.Transparent)),radius=size.minDimension/2)
            val r=size.minDimension*.38f
            drawCircle(mint.copy(alpha=.14f),radius=r,style=Stroke(2.dp.toPx()))
            drawArc(mint,-90f,270f*draw,false,Offset(center.x-r,center.y-r),androidx.compose.ui.geometry.Size(r*2,r*2),style=Stroke(4.dp.toPx(),cap=StrokeCap.Round))
        }
        FlowIcon("health",Modifier.size(66.dp),mint)
    }
}

@Composable
internal fun AuthGate(view:AuthView){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var updates by remember{mutableStateOf(false)}
    var appeared by remember{mutableStateOf(false)}
    LaunchedEffect(Unit){appeared=true}
    val bg=MaterialTheme.colorScheme.background
    val mint=MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(mint.copy(alpha=.10f),bg,bg)))){
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=28.dp,vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Spacer(Modifier.height(32.dp))
            AuthEmblem()
            Text("vitaflow.",style=MaterialTheme.typography.displayMedium,fontWeight=FontWeight.Bold,color=mint)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.auth_tagline),style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.auth_private),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(34.dp))
            AnimatedVisibility(appeared,enter=fadeIn(tween(420))+slideInVertically(tween(500)){it/6}){
                Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
                    Column(Modifier.padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)){
                        val account=view.account
                        when{
                            view.checking||busy->{CircularProgressIndicator(Modifier.size(32.dp));Text(stringResource(R.string.auth_connecting))}
                            !AccountAuth.configured->Text(stringResource(R.string.auth_not_configured))
                            account!=null->{
                                Box(Modifier.size(56.dp).background(mint.copy(alpha=.13f),CircleShape),contentAlignment=Alignment.Center){FlowIcon("health",tint=mint)}
                                Text(stringResource(if(account.status=="revoked")R.string.auth_revoked else R.string.auth_pending),style=MaterialTheme.typography.titleLarge,textAlign=TextAlign.Center)
                                Text(account.email,style=MaterialTheme.typography.bodyMedium,textAlign=TextAlign.Center)
                            }
                            view.hasSession->{
                                Text(stringResource(R.string.auth_reconnecting),style=MaterialTheme.typography.titleLarge,textAlign=TextAlign.Center)
                                Text(stringResource(R.string.auth_session_kept),textAlign=TextAlign.Center)
                            }
                            else->{
                                Text(stringResource(R.string.auth_welcome),style=MaterialTheme.typography.headlineSmall)
                                Text(stringResource(R.string.auth_intro),textAlign=TextAlign.Center,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(enabled=AccountAuth.nativeConfigured,onClick={
                                    busy=true;error=null
                                    scope.launch{
                                        try{nativeGoogle(context)}
                                        catch(e:CancellationException){throw e}
                                        catch(_:GetCredentialCancellationException){}
                                        catch(e:Exception){error=e.javaClass.simpleName}
                                        finally{busy=false}
                                    }
                                },modifier=Modifier.fillMaxWidth().height(54.dp),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color(0xFF202124))){
                                    Text("G",color=Color(0xFF4285F4),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                                    Spacer(Modifier.width(12.dp));Text(stringResource(R.string.auth_google),fontWeight=FontWeight.Medium)
                                }
                                if(!AccountAuth.nativeConfigured)Text(stringResource(R.string.auth_google_config),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                        if(AccountAuth.configured&&!busy&&!view.checking&&(account!=null||view.hasSession)){
                            Button(onClick={scope.launch{AccountAuth.check(context)}},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.refresh))}
                            TextButton(onClick={scope.launch{signOut(context)}}){Text(stringResource(R.string.auth_logout))}
                        }
                        (error?:view.error)?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.auth_privacy),textAlign=TextAlign.Center,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick={updates=!updates}){Text(stringResource(R.string.auth_updates))}
            AnimatedVisibility(updates){UpdatePanel()}
            Text("VITAFLOW  "+BuildConfig.VERSION_NAME,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun AccountSettings(account:AccessAccount){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var adminOpen by remember{mutableStateOf(false)}
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer),shape=RoundedCornerShape(24.dp)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Box(Modifier.size(54.dp).background(MaterialTheme.colorScheme.primaryContainer,CircleShape),contentAlignment=Alignment.Center){
                    FlowIcon("person",Modifier.size(28.dp),MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f)){
                    Text(stringResource(R.string.auth_account),style=MaterialTheme.typography.titleMedium)
                    Text(account.email,style=MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.auth_approved),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                }
            }
            if(account.admin)FlowSetting(stringResource(R.string.auth_admin),stringResource(R.string.studio_admin_note)){adminOpen=!adminOpen}
            TextButton(onClick={scope.launch{signOut(context)}}){Text(stringResource(R.string.auth_logout))}
        }
    }

    if(account.admin)AnimatedVisibility(adminOpen){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){AdminUsers()}}
}

@Composable
private fun AdminUsers(){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var accounts by remember{mutableStateOf<List<AccessAccount>>(emptyList())}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var confirm by remember{mutableStateOf<Pair<AccessAccount,String>?>(null)}
    fun refresh(){
        if(busy)return
        busy=true;error=null
        scope.launch{
            try{accounts=AccountAuth.list(context)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){error=e.message ?: e.javaClass.simpleName}
            finally{busy=false}
        }
    }
    LaunchedEffect(Unit){refresh()}
    Text(stringResource(R.string.auth_admin),style=MaterialTheme.typography.titleLarge)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        listOf("pending" to R.string.studio_pending_short,"approved" to R.string.studio_approved_short,"revoked" to R.string.studio_revoked_short).forEach{(status,label)->
            Card(Modifier.weight(1f),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
                Column(Modifier.padding(10.dp)){Text(accounts.count{it.status==status}.toString(),style=MaterialTheme.typography.headlineSmall);Text(stringResource(label),style=MaterialTheme.typography.labelSmall)}
            }
        }
    }
    TextButton(enabled=!busy,onClick={refresh()}){Text(stringResource(R.string.refresh))}
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    if(!busy&&accounts.isEmpty())Text(stringResource(R.string.auth_no_requests))
    accounts.sortedWith(compareBy<AccessAccount>{when(it.status){"pending"->0;"approved"->1;else->2}}.thenBy{it.email}).forEach{a->
        key(a.userId){
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(a.email,style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(when{a.admin->R.string.auth_admin;a.status=="approved"->R.string.auth_approved;a.status=="revoked"->R.string.auth_revoked;else->R.string.auth_pending}))
                    if(!a.admin){
                        if(a.status!="approved")Button(enabled=!busy,onClick={confirm=a to "approved"}){Text(stringResource(R.string.auth_approve))}
                        if(a.status!="revoked")TextButton(enabled=!busy,onClick={confirm=a to "revoked"}){Text(stringResource(R.string.auth_revoke))}
                    }
                }
            }
        }
    }
    confirm?.let{(a,status)->
        AlertDialog(onDismissRequest={confirm=null},title={Text(stringResource(if(status=="approved")R.string.auth_approve else R.string.auth_revoke))},text={Text(a.email)},
            confirmButton={TextButton(enabled=!busy,onClick={
                confirm=null;busy=true;error=null
                scope.launch{
                    try{AccountAuth.set(context,a.userId,status);accounts=AccountAuth.list(context)}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){error=e.message ?: e.javaClass.simpleName}
                    finally{busy=false}
                }
            }){Text(stringResource(R.string.diary_confirm))}},dismissButton={TextButton(onClick={confirm=null}){Text(stringResource(R.string.ai_cancel))}})
    }
}
