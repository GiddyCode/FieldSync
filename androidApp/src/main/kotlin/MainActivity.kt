package dev.giddy.field

import android.Manifest
import android.location.*
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import field.*
import field.Row as JobRow
import kotlinx.coroutines.delay

private val violet=Color(0xff7126e8)
private val amber=Color(0xff934700)
private val shape=RoundedCornerShape(16.dp)
private val categories=listOf("All categories","Cleaning","Repairs","Electrical","Plumbing")
private val photos=listOf(R.drawable.job1,android.R.drawable.ic_menu_manage,android.R.drawable.ic_menu_view,android.R.drawable.ic_menu_gallery,R.drawable.job5)

class MainActivity:ComponentActivity(){
 private val engine by lazy{androidField(applicationContext)}
 private var position by mutableStateOf<Location?>(null)
 private var active by mutableStateOf(false)
 private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()){if(it) locate()}
 private val manager by lazy{getSystemService(LocationManager::class.java)}
 private val listener=LocationListener { position=it }
 @Suppress("MissingPermission")
 private fun locate(){
  if(checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=0) return
  if(manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)){
   position=manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
   manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,60000L,100f,listener)
  }
 }
 override fun onStart(){super.onStart();active=true;locate()}
 override fun onStop(){active=false;manager.removeUpdates(listener);super.onStop()}
 override fun onDestroy(){engine.close();super.onDestroy()}
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  setContent{
   MaterialTheme(colorScheme=lightColorScheme(primary=violet,onSurface=Color(0xff181527),surface=Color.White)){
    var tick by remember{mutableIntStateOf(0)}
    DisposableEffect(engine){engine.notify={tick++};onDispose{engine.notify=null}}
    LaunchedEffect(active){while(active){engine.sync();delay(8000)}}
    Surface(Modifier.fillMaxSize()){
     Dashboard(engine,tick,position){permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)}
    }
   }
  }
 }
}
@Composable private fun Heading(label:String)=Text(label,fontSize=23.sp,fontWeight=FontWeight.Bold)
@Composable private fun Photo(row:JobRow,height:Int){
 Image(painterResource(photos.getOrElse(row.job.id-1){android.R.drawable.ic_menu_view}),null,
 Modifier.fillMaxWidth().height(height.dp).clip(shape),contentScale=ContentScale.Crop)
}
@Composable private fun JobLine(item:JobRow,open:()->Unit){
 Row(Modifier.fillMaxWidth().clickable(onClick=open).padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
  Box(Modifier.width(78.dp)){Photo(item,69)}
  Column(Modifier.weight(1f)){
   Text(item.job.title,fontWeight=FontWeight.Bold,fontSize=17.sp)
   Text(item.job.site,color=Color.DarkGray)
   if(item.pending) Text(if(item.remote!=null)"Review conflict" else "Sync pending",color=amber)
  }
  Text(if(item.km>=0)"%.1f km".format(item.km) else "›")
 }
 HorizontalDivider(color=Color(0xffeeeaf3))
}
@Composable private fun Dashboard(engine:Field,tick:Int,location:Location?,locate:()->Unit){
 var page by remember{mutableIntStateOf(0)}
 var selected by remember{mutableIntStateOf(0)}
 var category by remember{mutableStateOf(categories.first())}
 var query by remember{mutableStateOf("")}
 var nearest by remember{mutableStateOf(true)}
 val all=remember(tick,location){engine.list("",categories.first(),location?.latitude?:Double.NaN,location?.longitude?:Double.NaN)}
 val job=all.find{it.job.id==selected}
 val back={if(selected!=0) selected=0 else {page=0;query="";category=categories.first()}}
 BackHandler(page!=0 || selected!=0){back()}
 val scroll=rememberScrollState()
 LaunchedEffect(page,selected){scroll.scrollTo(0)}
 Column(Modifier.safeDrawingPadding().verticalScroll(scroll).padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
   if(page!=0 || selected!=0) TextButton(onClick={back()}){Text("‹ Back")}
   else Text("ϟ ",fontSize=34.sp,fontWeight=FontWeight.Black,color=violet)
   Text(if(job!=null)"WO-104"+job.job.id else if(page==1)"My jobs" else "FieldSync",fontWeight=FontWeight.Bold,fontSize=21.sp,modifier=Modifier.weight(1f))
   Text(engine.connection,Modifier.clip(shape).background(Color(0xfffff1db)).clickable{engine.sync()}.padding(9.dp),color=amber,fontSize=13.sp)
  }
  if(job!=null){
   Photo(job,190)
   Text(job.job.category,color=violet)
   Heading(job.job.title)
   Text(job.job.site)
   if(job.remote!=null){
    Heading("Two updates")
    Text("Choose which status to keep.")
    var choice by remember(job.remote){mutableStateOf<Boolean?>(null)}
    listOf(true,false).forEach{local->
     Row(Modifier.fillMaxWidth().clickable{choice=local},verticalAlignment=Alignment.CenterVertically){
      RadioButton(choice==local,{choice=local})
      Text(if(local)"On this phone · "+job.status else "On the server · "+job.remote)
     }
    }
    Button({engine.resolve(selected,choice==true)},Modifier.fillMaxWidth(),enabled=choice!=null){Text("Confirm choice")}
    TextButton({back()}){Text("Decide later")}
   }else{
    Heading("Work status")
    statuses.forEach{status->
     Row(Modifier.fillMaxWidth().clip(shape).background(if(job.status==status)Color(0xfff2ecff) else Color.White)
      .clickable{engine.change(selected,status)}.padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
      Text(status,Modifier.weight(1f));RadioButton(job.status==status,{engine.change(selected,status)})
     }
    }
    Text(if(job.pending)"Saved on this phone · Sync pending" else "Available offline",
     Modifier.fillMaxWidth().clip(shape).background(Color(0xfff2ecff)).padding(16.dp),color=violet)
   }
  }else{
   if(page==0) Heading("My work")
   OutlinedTextField(query,{query=it;page=1},Modifier.fillMaxWidth(),placeholder={Text("Search my jobs")},shape=shape,singleLine=true)
   if(page==0){
    Heading("Categories")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(18.dp)){
     categories.drop(1).forEachIndexed{i,c->
      Column(Modifier.clickable{category=c;page=1},horizontalAlignment=Alignment.CenterHorizontally){
       Box(Modifier.size(62.dp).clip(shape).background(listOf(Color(0xffefe7ff),Color(0xffffe7f3),Color(0xfffff4d8),Color(0xffe1f6ff))[i]),contentAlignment=Alignment.Center){Text(listOf("🧹","🔧","⚡","💧")[i],fontSize=26.sp)}
       Text(c,fontSize=13.sp)
      }
     }
    }
    Row(verticalAlignment=Alignment.CenterVertically){
     Heading(if(location==null)"Assigned jobs" else "Nearby jobs")
     Spacer(Modifier.weight(1f));TextButton({page=1}){Text("See all")}
    }
    if(location==null) TextButton(locate){Text("Use location for nearby jobs")}
    else Text("Based on last known location",color=Color.Gray)
    Row(horizontalArrangement=Arrangement.spacedBy(14.dp)){
     all.filter{it.status=="Assigned"}.take(2).forEach{r->
      Column(Modifier.weight(1f).clickable{selected=r.job.id}){
       Photo(r,140);Text(r.job.title,fontWeight=FontWeight.Bold)
       Text(if(r.km<0)r.job.site else "%.1f km".format(r.km))
      }
     }
    }
    val active=all.filter{it.pending || it.status=="In progress"}
    if(active.isNotEmpty()) Heading("In progress & pending")
    active.forEach{JobLine(it){selected=it.job.id}}
   }else{
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
     categories.forEach{c->FilterChip(category==c,{category=c},{Text(c)})}
    }
    val rows=engine.list(query,category,if(nearest)location?.latitude?:Double.NaN else Double.NaN,location?.longitude?:Double.NaN)
    if(location!=null) TextButton({nearest=!nearest}){Text(if(nearest)"Nearest first ✓" else "Sort by distance")}
    if(rows.isEmpty() && all.isNotEmpty()) Text("No matching jobs")
    rows.forEach{JobLine(it){selected=it.job.id}}
   }
   if(all.isEmpty()) Text(if(engine.connection=="Online")"No assigned jobs" else "Connect to load your first assignments")
  }
 }
}
