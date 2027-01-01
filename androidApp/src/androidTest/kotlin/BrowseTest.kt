package dev.giddy.field
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.assertTrue

class BrowseTest {
 @Test fun launch(){
  val instrumentation=InstrumentationRegistry.getInstrumentation()
  val context=instrumentation.targetContext
  val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  instrumentation.waitForIdleSync()
  try{assertTrue(activity.hasWindowFocus() || activity.window.decorView.isShown)}
  finally{activity.finish()}
 }
}
