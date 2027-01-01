package field

import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import kotlinx.coroutines.*
import kotlinx.serialization.*
import kotlinx.serialization.json.Json
import kotlin.math.*
import kotlin.uuid.*

@Serializable data class Job(val id:Int,val title:String,val site:String,val category:String,
 val lat:Double,val lon:Double,val status:String="Assigned",val version:Int=0)
@Serializable data class Edit(val key:String,val id:Int,val version:Int,val status:String)
@Serializable data class ResultRow(val job:Job,val conflict:Boolean)
@Serializable data class Snapshot(val jobs:List<Job> = emptyList(),val queue:List<Edit> = emptyList(),
 val conflicts:Map<Int,Job> = emptyMap())
val statuses=listOf("Assigned","In progress","Completed")

@OptIn(ExperimentalUuidApi::class)
fun Snapshot.change(id:Int,status:String):Snapshot {
 require(status in statuses && id !in conflicts)
 val job=jobs.single{it.id==id}
 val pending=queue.filter{it.id==id}
 if((pending.lastOrNull()?.status ?: job.status)==status) return this
 return copy(queue=queue+Edit(Uuid.random().toString(),id,job.version+pending.size,status))
}

fun Snapshot.resolve(id:Int,local:Boolean):Snapshot {
 val remote=conflicts.getValue(id)
 val desired=queue.last{it.id==id}.status
 val next=copy(jobs=jobs.map{if(it.id==id) remote else it},queue=queue.filterNot{it.id==id},conflicts=conflicts-id)
 return if(local) next.change(id,desired) else next
}

fun Snapshot.receive(edit:Edit,r:ResultRow):Snapshot {
 require(queue.first{it.id==edit.id}==edit && r.job.id==edit.id)
 return if(r.conflict) copy(conflicts=conflicts+(edit.id to r.job))
 else copy(jobs=jobs.map{if(it.id==edit.id) r.job else it},queue=queue-edit)
}

data class Row(val job:Job,val status:String,val pending:Boolean,val remote:String?,val km:Double)
fun Snapshot.rows(query:String,category:String,lat:Double,lon:Double):List<Row> =
 jobs.filter{(category=="All categories" || category==it.category) &&
 (it.title+" "+it.site).contains(query.trim(),true)}.map { j ->
 val edit=queue.lastOrNull{it.id==j.id}
 val rad=PI/180
 val a=sin((lat-j.lat)*rad/2).pow(2)+cos(lat*rad)*cos(j.lat*rad)*sin((lon-j.lon)*rad/2).pow(2)
 Row(j,edit?.status ?: j.status,edit!=null,conflicts[j.id]?.status,
 if(lat.isNaN()) -1.0 else 12742*asin(sqrt(a.coerceIn(0.0,1.0))))
 }.sortedBy{it.km}

class Store(private val db:Database) {
 var state=db.stateQueries.readState().executeAsOneOrNull()?.let{Json.decodeFromString<Snapshot>(it)} ?: Snapshot()
 private set
 fun save(next:Snapshot) {
  if(next==state) return
  db.stateQueries.saveState(Json.encodeToString(next))
  state=next
 }
}

// Both native adapters call this facade on the main thread. Ktor suspends during I/O.
class Field(private val store:Store,private val url:String) {
 private val client=HttpClient { expectSuccess=true; install(io.ktor.client.plugins.HttpTimeout){ requestTimeoutMillis=6000 } }
 private val scope=MainScope()
 private var busy=false
 var connection="Checking"
 private set
 var notify:(()->Unit)?=null
 fun list(q:String,c:String,lat:Double,lon:Double)=store.state.rows(q,c,lat,lon)
 fun change(id:Int,status:String)=commit{it.change(id,status)}
 fun resolve(id:Int,local:Boolean)=commit{it.resolve(id,local)}
 private fun commit(action:(Snapshot)->Snapshot) {
  try { store.save(action(store.state)) } catch(e:Exception){ connection="Save failed"; notify?.invoke(); return }
  notify?.invoke()
  sync()
 }
 fun close(){scope.cancel();client.close()}
 fun sync(){
  if(busy) return
  busy=true
  scope.launch {
   try {
    while(true){
     val edit=store.state.queue.firstOrNull{it.id !in store.state.conflicts} ?: break
     val response=client.post(url+"/jobs"){setBody(Json.encodeToString(edit))}.bodyAsText()
     store.save(store.state.receive(edit,Json.decodeFromString(response)))
     notify?.invoke()
    }
    val jobs=Json.decodeFromString<List<Job>>(client.get(url+"/jobs").bodyAsText())
    val current=store.state
    val locked=current.queue.map{it.id}
    store.save(current.copy(jobs=jobs.filterNot{it.id in locked}+current.jobs.filter{it.id in locked}))
    connection="Online"
   } catch(e:CancellationException){throw e}
   catch(e:io.ktor.client.plugins.ResponseException){connection="Sync error"}
   catch(e:Exception){connection="Offline"}
   finally {busy=false; notify?.invoke()}
  }
 }
}
