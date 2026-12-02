package com.deadrater.vitaflow.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal val FlowProtein = Color(0xFF70E1A5)
internal val FlowFat = Color(0xFFFFC371)
internal val FlowCarbs = Color(0xFFC5A1F4)

@Composable
internal fun FlowIcon(kind:String, modifier:Modifier=Modifier.size(24.dp), tint:Color=MaterialTheme.colorScheme.onSurface) {
    Canvas(modifier) {
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero) {
            val stroke=Stroke(width=1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            fun line(x1:Float,y1:Float,x2:Float,y2:Float)=drawLine(tint,Offset(x1,y1),Offset(x2,y2),1.8f,StrokeCap.Round)
            fun path(block:Path.()->Unit)=drawPath(Path().apply(block),tint,style=stroke)
            when(kind){
                "home" -> {
                    path{moveTo(3f,10f);lineTo(12f,3f);lineTo(21f,10f);lineTo(21f,21f);lineTo(15f,21f);lineTo(15f,14f);lineTo(9f,14f);lineTo(9f,21f);lineTo(3f,21f);close()}
                }
                "food" -> {drawCircle(tint,9f,Offset(12f,12f),style=stroke);line(7f,12f,17f,12f);line(12f,7f,12f,17f)}
                "health" -> path{moveTo(12f,21f);cubicTo(9f,18f,2f,13f,2f,8f);cubicTo(2f,2f,9f,1f,12f,6f);cubicTo(15f,1f,22f,2f,22f,8f);cubicTo(22f,13f,15f,18f,12f,21f);close()}
                "settings" -> {drawCircle(tint,8f,Offset(12f,12f),style=stroke);drawCircle(tint,3f,Offset(12f,12f),style=stroke);for(i in 0..7){val a=i*Math.PI/4;line(12f+8f*kotlin.math.cos(a).toFloat(),12f+8f*kotlin.math.sin(a).toFloat(),12f+11f*kotlin.math.cos(a).toFloat(),12f+11f*kotlin.math.sin(a).toFloat())}}
                "camera" -> {path{moveTo(3f,6f);lineTo(8f,6f);lineTo(10f,3f);lineTo(14f,3f);lineTo(16f,6f);lineTo(21f,6f);lineTo(21f,20f);lineTo(3f,20f);close()};drawCircle(tint,4f,Offset(12f,13f),style=stroke)}
                "gallery" -> {path{moveTo(3f,3f);lineTo(21f,3f);lineTo(21f,21f);lineTo(3f,21f);close()};drawCircle(tint,2f,Offset(8f,8f),style=stroke);path{moveTo(3f,18f);lineTo(10f,11f);lineTo(15f,16f);lineTo(18f,13f);lineTo(21f,16f)}}
                "activity" -> path{moveTo(2f,12f);lineTo(7f,12f);lineTo(10f,4f);lineTo(14f,20f);lineTo(17f,12f);lineTo(22f,12f)}
                "moon" -> path{moveTo(20f,15f);cubicTo(12f,19f,5f,11f,10f,3f);cubicTo(2f,4f,1f,14f,6f,19f);cubicTo(12f,25f,20f,22f,20f,15f);close()}
                "flame" -> path{moveTo(12f,2f);cubicTo(19f,10f,23f,15f,18f,20f);cubicTo(14f,24f,6f,23f,4f,17f);cubicTo(2f,12f,7f,8f,9f,6f);lineTo(11f,12f);lineTo(12f,2f);close()}
                "person" -> {drawCircle(tint,4f,Offset(12f,7f),style=stroke);path{moveTo(4f,21f);cubicTo(4f,10f,20f,10f,20f,21f)}}
                "shield" -> path{moveTo(12f,2f);lineTo(21f,6f);lineTo(20f,14f);quadraticBezierTo(18f,20f,12f,22f);quadraticBezierTo(6f,20f,4f,14f);lineTo(3f,6f);close()}
                "chevron" -> path{moveTo(9f,5f);lineTo(16f,12f);lineTo(9f,19f)}
                "check" -> path{moveTo(4f,12f);lineTo(10f,18f);lineTo(20f,6f)}
                else -> {drawCircle(tint,9f,Offset(12f,12f),style=stroke);line(12f,7f,12f,13f);drawCircle(tint,1f,Offset(12f,17f))}
            }
        }
    }
}

@Composable
internal fun FlowCalorieCard(day:DiaryDay, empty:Boolean, goal:Int?, onGoal:()->Unit) {
    val energy=day.budget.amount
    val known=energy ?: if(empty)0.0 else null
    val primary=MaterialTheme.colorScheme.primary
    val track=MaterialTheme.colorScheme.onSurface.copy(alpha=0.10f)
    val ratio=if(goal!=null && known!=null)(known/goal).toFloat().coerceIn(0f,1f) else 0f
    val arc by animateFloatAsState(ratio, animationSpec=tween(900,easing=FastOutSlowInEasing),label="calories")
    val number by animateFloatAsState((known ?: 0.0).toFloat(),animationSpec=tween(650),label="amount")
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer),shape=RoundedCornerShape(28.dp)){
        Column(Modifier.fillMaxWidth().padding(14.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(stringResource(R.string.flow_energy),style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
                TextButton(onClick=onGoal){Text(stringResource(R.string.flow_goal))}
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(142.dp),contentAlignment=Alignment.Center){
                Canvas(Modifier.fillMaxSize()){
                    val inset=10.dp.toPx()
                    val bounds=Size(size.width-2*inset,size.height-2*inset)
                    drawArc(track,-90f,360f,false,Offset(inset,inset),bounds,style=Stroke(12.dp.toPx(),cap=StrokeCap.Round))
                    if(arc>0f)drawArc(Brush.sweepGradient(listOf(primary.copy(alpha=.55f),primary,primary)), -90f,360f*arc,false,Offset(inset,inset),bounds,style=Stroke(12.dp.toPx(),cap=StrokeCap.Round))
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Text(if(known==null)"—" else number.roundToInt().toString()+if(!empty&&!day.budget.complete)"*" else "",style=MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.flow_kcal),color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(goal!=null)Text(stringResource(R.string.flow_of_goal,goal),style=MaterialTheme.typography.labelMedium)
                }
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                listOf(Nutrient.PROTEIN to FlowProtein,Nutrient.FAT to FlowFat,Nutrient.CARBS to FlowCarbs).forEach{(n,c)->
                    val total=day.totals.getValue(n)
                    Row(Modifier.fillMaxWidth().background(c.copy(alpha=.10f),RoundedCornerShape(10.dp)).padding(7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        Box(Modifier.size(7.dp).background(c,RoundedCornerShape(50)))
                        Text(stringResource(n.label),style=MaterialTheme.typography.labelSmall,modifier=Modifier.weight(1f))
                        Text(total.amount?.let{stringResource(R.string.flow_grams,it)+if(total.complete)"" else "*"} ?: if(empty)"0" else "—",style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
            }
            if(goal!=null && known!=null && (empty||day.budget.complete))Text(stringResource(if(known<=goal)R.string.flow_remaining else R.string.flow_over,kotlin.math.abs(goal-known)),style=MaterialTheme.typography.bodyMedium,color=primary)
            if(!empty&&!day.budget.complete)Text(stringResource(R.string.nutr_partial),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
internal fun FlowSetting(title:String,subtitle:String,onClick:()->Unit){
    Card(onClick=onClick,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(title,style=MaterialTheme.typography.titleMedium)
                Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowIcon("chevron",tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
