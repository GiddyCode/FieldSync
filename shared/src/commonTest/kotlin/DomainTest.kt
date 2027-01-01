package field
import kotlin.test.*

class DomainTest {
 val job=Job(1,"AC repair","Oak House","Repairs",43.66,-79.38)
 val base=Snapshot(listOf(job))
 @Test fun search(){
  assertEquals(1,base.rows("oak","Repairs",Double.NaN,0.0).size)
  assertTrue(base.rows("oak","Cleaning",0.0,0.0).isEmpty())
 }
 @Test fun nearby(){
  val s=Snapshot(listOf(job,job.copy(id=2,lat=43.65)))
  assertEquals(2,s.rows("","All categories",43.65,-79.38).first().job.id)
  assertEquals(-1.0,s.rows("","All categories",Double.NaN,0.0).first().km)
 }
 @Test fun invalid(){assertFailsWith<IllegalArgumentException>{base.change(1,"Lost")}}
 @Test fun ordered(){
  val s=base.change(1,"In progress").change(1,"In progress").change(1,"Completed")
  assertEquals(listOf(0,1),s.queue.map{it.version})
  assertFails{ s.receive(s.queue.last(),ResultRow(job,false)) }
  val next=s.receive(s.queue.first(),ResultRow(job.copy(status="In progress",version=1),false))
  assertEquals("Completed",next.queue.single().status)
 }
 @Test fun race(){
  val s=base.change(1,"Completed")
  val remote=job.copy(status="In progress",version=1)
  val conflict=s.receive(s.queue.single(),ResultRow(remote,true))
  assertEquals(Snapshot(listOf(remote)),conflict.resolve(1,false))
  val retry=conflict.resolve(1,true)
  assertNotEquals(s.queue.first().key,retry.queue.first().key)
  assertEquals(1,retry.queue.single().version)
  assertTrue(retry.receive(retry.queue.first(),ResultRow(job.copy(version=2),true)).conflicts.isNotEmpty())
 }
}
