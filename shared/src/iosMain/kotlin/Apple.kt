package field
fun iosField()=Field(Store(Database(app.cash.sqldelight.driver.native.NativeSqliteDriver(Database.Schema,"field.db"))),"http://127.0.0.1:8080")
