import field.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.application.*
import io.ktor.server.routing.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import field.Job
import kotlinx.serialization.*
import kotlinx.serialization.json.Json
import java.sql.*

private val wire=Json { encodeDefaults=true }

fun connect()=DriverManager.getConnection(System.getenv("DB_URL")?:"jdbc:postgresql://localhost:55432/postgres","postgres",System.getenv("DB_PASSWORD")?:error("Set DB_PASSWORD"))
fun seed()=connect().use { db ->
 db.createStatement().use {
  it.execute("CREATE TABLE IF NOT EXISTS orders(id int primary key, technician int not null, body text not null)")
  it.execute("CREATE TABLE IF NOT EXISTS receipts(technician int, token text, request text, response text, primary key(technician,token))")
 }
 listOf(Job(1,"AC repair","Oak House","Repairs",43.6604,-79.3832),
 Job(2,"Valve check","West Annex","Plumbing",43.6658,-79.3832),
 Job(3,"Pump inspection","North Station","Repairs",43.6721,-79.3832,"In progress"),
 Job(4,"Deep cleaning","Park Offices","Cleaning",43.682,-79.3832),
 Job(5,"Panel check","Mill Road","Electrical",43.6937,-79.3832),
 Job(6,"Private","Other","Electrical",0.0,0.0)).forEach { job ->
 db.prepareStatement("INSERT INTO orders VALUES(?,?,?) ON CONFLICT DO NOTHING").use{
 it.setInt(1,job.id);it.setInt(2,if(job.id==6) 2 else 1);it.setString(3,Json.encodeToString(job));it.executeUpdate()
 }}
}
fun assigned(actor:Int)=connect().use{db->
 db.prepareStatement("SELECT body FROM orders WHERE technician=? ORDER BY id").use{
 it.setInt(1,actor)
 it.executeQuery().use{rs->buildList<Job>{while(rs.next()) add(Json.decodeFromString(rs.getString(1)))}}
 }}
fun applyEdit(actor:Int,e:Edit):ResultRow=connect().use{db->
 require(e.status in statuses && e.key.length in 1..64)
 db.autoCommit=false
 try {
 // Serialize retries even when the original transaction is still pending.
 db.prepareStatement("SELECT pg_advisory_xact_lock(?,?)").use{
 it.setInt(1,actor);it.setInt(2,e.key.hashCode());it.execute()}
 val request=Json.encodeToString(e)
 db.prepareStatement("SELECT request,response FROM receipts WHERE technician=? AND token=?").use{
 it.setInt(1,actor);it.setString(2,e.key)
 it.executeQuery().use{rs-> if(rs.next()){
 require(rs.getString(1)==request)
 val saved=Json.decodeFromString<ResultRow>(rs.getString(2))
 db.commit()
 return saved
 }}}
 val old=db.prepareStatement("SELECT body FROM orders WHERE id=? AND technician=? FOR UPDATE").use{
 it.setInt(1,e.id);it.setInt(2,actor)
 it.executeQuery().use{rs->require(rs.next());Json.decodeFromString<Job>(rs.getString(1))}}
 val result=if(old.version!=e.version) ResultRow(old,true) else {
 val next=old.copy(version=old.version+1,status=e.status)
 db.prepareStatement("UPDATE orders SET body=? WHERE id=?").use{
 it.setString(1,Json.encodeToString(next));it.setInt(2,e.id);it.executeUpdate()}
 ResultRow(next,false)
 }
 db.prepareStatement("INSERT INTO receipts VALUES(?,?,?,?)").use{
 it.setInt(1,actor);it.setString(2,e.key);it.setString(3,request);it.setString(4,Json.encodeToString(result));it.executeUpdate()}
 db.commit()
 result
 }catch(t:Throwable){db.rollback();throw t}
}
fun main(){
 seed()
 embeddedServer(Netty,port=8080,host="127.0.0.1"){
 routing {
 get("/jobs"){call.respondText(wire.encodeToString(withContext(Dispatchers.IO){assigned(1)}),ContentType.Application.Json)}
 post("/jobs"){
 try{
 val edit=Json.decodeFromString<Edit>(call.receiveText())
 val result=withContext(Dispatchers.IO){applyEdit(1,edit)}
 call.respondText(wire.encodeToString(result),ContentType.Application.Json)
 }catch(e:IllegalArgumentException){call.respond(HttpStatusCode.BadRequest)}
 }
 }
 }.start(wait=true)
}
