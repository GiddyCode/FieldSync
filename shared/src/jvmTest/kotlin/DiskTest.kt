package field
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.*
class DiskTest {
 @Test fun reopen(){
  val path="jdbc:sqlite:"+java.io.File.createTempFile("field",".db").apply{deleteOnExit()}.absolutePath
  val saved=DomainTest().base.change(1,"Completed")
  JdbcSqliteDriver(path).use { Database.Schema.create(it);Store(Database(it)).save(saved) }
  JdbcSqliteDriver(path).use { driver->
   val db=Database(driver)
   assertEquals(saved,Store(db).state)
   db.transaction { db.stateQueries.saveState("invalid");rollback() }
   assertEquals(saved,Store(db).state)
  }
 }
}
