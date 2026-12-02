package com.deadrater.vitaflow.lab

import android.content.Intent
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

@Composable
internal fun AuthGate(view:AuthView){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        Text("VITAFLOW",style=MaterialTheme.typography.displaySmall,color=MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.auth_private),style=MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))
        val account=view.account
        if(view.checking||busy)CircularProgressIndicator()
        else if(!AccountAuth.configured)Text(stringResource(R.string.auth_not_configured))
        else if(account!=null){
            Text(account.email)
            Text(stringResource(if(account.status=="revoked")R.string.auth_revoked else R.string.auth_pending))
        }else Button(onClick={
            busy=true;error=null
            scope.launch{
                try{context.startActivity(Intent(Intent.ACTION_VIEW,AccountAuth.begin(context)))}
                catch(e:CancellationException){throw e}
                catch(e:Exception){error=e.message ?: e.javaClass.simpleName}
                finally{busy=false}
            }
        },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.auth_google))}
        if(AccountAuth.configured&&!busy){
            TextButton(onClick={scope.launch{AccountAuth.check(context)}}){Text(stringResource(R.string.refresh))}
            TextButton(onClick={scope.launch{AccountAuth.logout(context)}}){Text(stringResource(R.string.auth_logout))}
        }
        (error?:view.error)?.let{Text(it,color=MaterialTheme.colorScheme.error)}
        Spacer(Modifier.height(20.dp))
        UpdatePanel()
    }
}

@Composable
internal fun AccountSettings(account:AccessAccount){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var adminOpen by remember{mutableStateOf(false)}
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.auth_account),style=MaterialTheme.typography.titleLarge)
            Text(account.email)
            Text(stringResource(R.string.auth_local_note),style=MaterialTheme.typography.bodySmall)
            if(account.admin)Button(onClick={adminOpen=!adminOpen},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.auth_admin))}
            TextButton(onClick={scope.launch{AccountAuth.logout(context)}}){Text(stringResource(R.string.auth_logout))}
        }
    }
    if(account.admin&&adminOpen)AdminUsers()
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
    TextButton(enabled=!busy,onClick={refresh()}){Text(stringResource(R.string.refresh))}
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    if(!busy&&accounts.isEmpty())Text(stringResource(R.string.auth_no_requests))
    accounts.sortedWith(compareBy<AccessAccount>{when(it.status){"pending"->0;"approved"->1;else->2}}.thenBy{it.email}).forEach{a->
        key(a.userId){
            Card(Modifier.fillMaxWidth()){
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
