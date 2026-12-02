package com.deadrater.vitaflow.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp

@Composable
internal fun FoodArtwork(symbol:String,modifier:Modifier=Modifier.size(76.dp)){
    Canvas(modifier){
        val unit=minOf(size.width,size.height)/100f
        translate((size.width-100*unit)/2,(size.height-100*unit)/2){
            scale(unit,unit,Offset.Zero){
                fun c(v:Long)=Color(v)
                val white=c(0xFFF6F0DF);val green=c(0xFF68C95E)
                fun oval(x:Float,y:Float,w:Float,h:Float,a:Color,b:Color=a){
                    drawOval(Brush.verticalGradient(listOf(a,b),y,y+h),Offset(x,y),Size(w,h))
                }
                fun stroke(a:Color,w:Float,block:Path.()->Unit){drawPath(Path().apply(block),a,style=Stroke(w,cap=StrokeCap.Round,join=StrokeJoin.Round))}
                fun plate(){
                    oval(8f,66f,84f,16f,c(0x33000000))
                    oval(5f,33f,90f,41f,c(0xFFCAD7CD),c(0xFF83988C))
                    oval(9f,27f,82f,40f,white,c(0xFFCED8CE))
                    oval(19f,34f,62f,25f,c(0xFFE0E7DF),c(0xFFF7F5E9))
                }
                fun bowl(a:Color,b:Color){
                    oval(13f,72f,74f,13f,c(0x33000000))
                    drawPath(Path().apply{moveTo(8f,43f);cubicTo(12f,78f,29f,81f,50f,81f);cubicTo(71f,81f,88f,78f,92f,43f);close()},Brush.verticalGradient(listOf(white,c(0xFF82968B)),43f,81f))
                    oval(8f,25f,84f,38f,white,c(0xFFBBCDC0))
                    oval(13f,29f,74f,30f,a,b)
                }
                fun herbs(x:Float,y:Float){
                    oval(x,y,9f,4f,c(0xFF86D75D),c(0xFF238044))
                    oval(x+5,y-5,4f,10f,green,c(0xFF238044))
                }
                when(symbol){
                    "🍲"->{bowl(c(0xFFF18042),c(0xFF9C271A));for(i in 0..6){val x=24f+(i*19%50);val y=36f+(i*11%16);oval(x,y,8f,5f,c(0xFFFFC45B),c(0xFFD87D32))};oval(39f,34f,22f,12f,white,c(0xFFDED8C7));herbs(46f,39f)}
                    "🍝","🍜","🥣","🍚","🍛"->{
                        bowl(if(symbol=="🍚")white else c(0xFFEBC77D),if(symbol=="🍚")c(0xFFCFC5AA) else c(0xFFB36B2B))
                        if(symbol=="🍝"||symbol=="🍜") for(i in 0..11){
                            val y=34f+i*1.6f
                            stroke(if(i%2==0)c(0xFFF5CE6B) else c(0xFFDA8F32),3.5f){moveTo(23f,y);cubicTo(36f,y-7,58f,y+8,78f,y-1)}
                        }else for(i in 0..29){val x=22f+(i*17%56);val y=34f+(i*7%21);oval(x,y,5f,3f,if(symbol=="🍚")white else c(0xFFFFDC9A),c(0xFFD1AB6A))}
                        herbs(47f,40f)
                    }
                    "🥗","🥕"->{bowl(c(0xFF75B74B),c(0xFF306A39));for(i in 0..14){val x=20f+(i*23%59);val y=33f+(i*13%21);oval(x,y,11f,7f,if(i%3==0)c(0xFFF36A47) else if(i%3==1)c(0xFFB8E46D) else green,c(0xFF3C8742))};for(i in 0..3)oval(29f+i*11,44f-i%2*5,7f,7f,white)}
                    "🥩","🥓","🍗","🐟"->{
                        plate()
                        val a=when(symbol){"🍗"->c(0xFFE9B56D);"🐟"->c(0xFFF7A07A);else->c(0xFFBD7752)}
                        val b=when(symbol){"🍗"->c(0xFF9D4D24);"🐟"->c(0xFFC34D39);else->c(0xFF663820)}
                        for(i in 0..2)oval(22f+i*11,31f-i*2,48f,24f,a,b)
                        for(i in 0..5)stroke(if(symbol=="🐟")c(0xFFFFDDCA) else c(0xFF784529),2f){moveTo(29f+i*8,36f);lineTo(36f+i*8,49f)}
                        herbs(73f,51f)
                    }
                    "🍳","🥚"->{plate();oval(23f,30f,53f,28f,white,c(0xFFEEE1BE));oval(39f,34f,22f,20f,c(0xFFFFD35C),c(0xFFF3A61D))}
                    "🥟","🥔"->{plate();for(i in 0..5){val x=18f+i%3*21;val y=27f+i/3*15;oval(x,y,25f,19f,c(0xFFF4DCAC),c(0xFFC99550));stroke(c(0xFFE4B978),1.7f){moveTo(x+5,y+5);quadraticBezierTo(x+13,y+13,x+21,y+5)}}}
                    "🍔"->{oval(15f,76f,70f,9f,c(0x33000000));oval(13f,59f,74f,19f,c(0xFFE8A64F),c(0xFFB36B28));oval(12f,49f,76f,17f,c(0xFF743A24),c(0xFF49281C));oval(11f,44f,78f,10f,c(0xFF81C75E),c(0xFF43863D));oval(14f,40f,72f,9f,c(0xFFF05239));oval(12f,21f,76f,26f,c(0xFFF8C97B),c(0xFFD58C36));for(i in 0..7)oval(23f+i*7,30f+(i*5%9),4f,2f,white)}
                    "🍕"->{plate();oval(17f,23f,66f,43f,c(0xFFE7A94D),c(0xFFC07731));oval(22f,27f,56f,35f,c(0xFFF8D46B),c(0xFFE99642));for(i in 0..6)oval(28f+i*13%43,32f+i*7%22,10f,7f,c(0xFFC94631),c(0xFF8F2B20));herbs(47f,43f)}
                    "🍰","🥐","🍞"->{plate();drawPath(Path().apply{moveTo(25f,33f);lineTo(68f,24f);lineTo(78f,42f);lineTo(78f,60f);lineTo(25f,66f);close()},Brush.verticalGradient(listOf(c(0xFFFFE0AB),c(0xFFD4954F)),24f,66f));stroke(white,5f){moveTo(28f,46f);lineTo(75f,39f)};stroke(c(0xFFF8D8B1),4f){moveTo(28f,57f);lineTo(75f,51f)};oval(45f,23f,16f,16f,c(0xFFC63E40))}
                    "🍎","🍌"->{oval(18f,72f,64f,11f,c(0x33000000));oval(17f,26f,41f,49f,c(0xFFF87959),c(0xFFBA3130));oval(43f,26f,40f,49f,c(0xFFE75A44),c(0xFFAA2829));stroke(c(0xFF87613D),4f){moveTo(50f,30f);lineTo(55f,17f)};herbs(55f,19f);oval(26f,35f,8f,17f,c(0x66FFFFFF))}
                    "☕","🍵","🥛"->{oval(12f,72f,78f,12f,c(0x33000000));oval(13f,59f,74f,18f,white,c(0xFF8CA99B));drawOval(c(0xFFC9D8CA),Offset(66f,34f),Size(25f,25f),style=Stroke(5f));drawPath(Path().apply{moveTo(23f,34f);lineTo(30f,67f);quadraticBezierTo(50f,78f,69f,67f);lineTo(77f,34f);close()},Brush.verticalGradient(listOf(white,c(0xFFA8BEB0)),34f,75f));oval(23f,25f,54f,19f,white);oval(28f,28f,44f,13f,if(symbol=="🥛")white else c(0xFFB46B36),c(0xFF744121))}
                    else->{plate();oval(25f,32f,48f,23f,c(0xFFEAC276),c(0xFFC78A47));herbs(45f,38f)}
                }
            }
        }
    }
}
