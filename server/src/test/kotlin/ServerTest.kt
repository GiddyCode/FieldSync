import field.*
import kotlin.test.*
import java.util.UUID
import java.util.concurrent.*
class ServerTest {
 @Test fun replay(){
  seed()
  val jobs=assigned(1)
  assertTrue(jobs.none{it.id==6})
  val order=jobs.first()
  val edit=Edit(UUID.randomUUID().toString(),order.id,order.version,"Completed")
  val pool=Executors.newFixedThreadPool(4)
  try{
   val results=pool.invokeAll(List(4){Callable{applyEdit(1,edit)}}).map{it.get()}
   assertEquals(1,results.distinct().size)
   assertEquals(order.version+1,assigned(1).first().version)
   assertEquals(results.first(),applyEdit(1,edit))
   assertFailsWith<IllegalArgumentException>{applyEdit(1,edit.copy(status="Assigned"))}
   assertFailsWith<IllegalArgumentException>{applyEdit(2,edit)}
   assertTrue(applyEdit(1,edit.copy(key=UUID.randomUUID().toString())).conflict)
  }finally{pool.shutdown()}
 }
}
