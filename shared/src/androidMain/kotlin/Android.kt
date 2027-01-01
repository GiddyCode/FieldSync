package field
fun androidField(context:android.content.Context)=Field(Store(Database(app.cash.sqldelight.driver.android.AndroidSqliteDriver(Database.Schema,context,"field.db"))),"http://10.0.2.2:8080")
