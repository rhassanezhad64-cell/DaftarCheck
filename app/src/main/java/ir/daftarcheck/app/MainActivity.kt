package ir.daftarcheck.app

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("checks", MODE_PRIVATE) }
    private lateinit var list: LinearLayout
    private val green = Color.rgb(18, 59, 53)
    private fun checks(): JSONArray = try { JSONArray(prefs.getString("items", "[]")) } catch (_: Exception) { JSONArray() }
    private fun save(a: JSONArray) { prefs.edit().putString("items", a.toString()).apply(); render() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); createChannel(); requestNotificationPermission(); buildUi(); render() }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) { val c = NotificationChannel("check_due", "یادآوری سررسید چک", NotificationManager.IMPORTANCE_HIGH); c.description = "یادآوری یک روز قبل و روز سررسید"; getSystemService(NotificationManager::class.java).createNotificationChannel(c) }
    }
    private fun requestNotificationPermission() { if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 22) }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(244,247,246)) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20),dp(24),dp(20),dp(22)); setBackgroundColor(green) }
        header.addView(TextView(this).apply { text="دفتر چک من"; textSize=24f; setTextColor(Color.WHITE); gravity=Gravity.RIGHT })
        header.addView(TextView(this).apply { text="ثبت و پیگیری سررسید چک‌ها"; textSize=13f; setTextColor(Color.LTGRAY); gravity=Gravity.RIGHT })
        root.addView(header)
        val add = Button(this).apply { text="＋ ثبت چک جدید"; setOnClickListener { addCheck() } }
        root.addView(add, LinearLayout.LayoutParams(-1, dp(54)).apply { setMargins(dp(14),dp(12),dp(14),dp(8)) })
        val summary = TextView(this).apply { id=1001; textSize=14f; setTextColor(green); gravity=Gravity.RIGHT; setPadding(dp(16),dp(8),dp(16),dp(8)) }
        root.addView(summary)
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(12),dp(4),dp(12),dp(20)) }
        scroll.addView(list); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        val backup = Button(this).apply { text="خروجی پشتیبان (JSON)"; setOnClickListener { exportData() } }
        root.addView(backup, LinearLayout.LayoutParams(-1,dp(48)).apply { setMargins(dp(14),dp(4),dp(14),dp(12)) })
        setContentView(root)
    }

    private fun addCheck() {
        val box = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(8),0,dp(8),0) }
        fun field(hint: String): EditText { val e=EditText(this); e.hint=hint; e.textSize=14f; box.addView(e); return e }
        val bank = Spinner(this); bank.adapter=ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("صادرات","مسکن","ملی","ملت","تجارت","سپه","سایر")); box.addView(bank)
        val kind = Spinner(this); kind.adapter=ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("دریافتی","پرداختی")); box.addView(kind)
        val amount=field("مبلغ به تومان") .apply { inputType=android.text.InputType.TYPE_CLASS_NUMBER }
        val number=field("شماره چک (اختیاری)")
        val person=field("طرف حساب (اختیاری)")
        val dateButton=Button(this).apply { text="انتخاب تاریخ سررسید" }; box.addView(dateButton)
        var due=""
        dateButton.setOnClickListener { val c=Calendar.getInstance(); DatePickerDialog(this,{ _,y,m,d -> due=String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d); dateButton.text="سررسید: $due" },c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show() }
        AlertDialog.Builder(this).setTitle("ثبت چک جدید").setView(box).setNegativeButton("انصراف",null).setPositiveButton("ذخیره") { _,_ ->
            val amt=amount.text.toString().toLongOrNull()
            if (amt==null || amt<=0 || due.isBlank()) { Toast.makeText(this,"مبلغ و تاریخ سررسید را وارد کنید",Toast.LENGTH_LONG).show(); return@setPositiveButton }
            val id=UUID.randomUUID().toString(); val item=JSONObject().put("id",id).put("bank",bank.selectedItem.toString()).put("kind",kind.selectedItem.toString()).put("amount",amt).put("number",number.text.toString()).put("person",person.text.toString()).put("due",due).put("done",false)
            val a=checks(); a.put(item); save(a); ReminderScheduler.schedule(this,id,item.getString("bank"),amt,due)
            Toast.makeText(this,"چک ذخیره شد و یادآوری تنظیم شد",Toast.LENGTH_LONG).show()
        }.show()
    }

    private fun render() {
        if (!::list.isInitialized) return
        list.removeAllViews(); val a=checks(); var pending=0; var late=0; val today=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date())
        val sorted=(0 until a.length()).map { a.getJSONObject(it) }.sortedBy { it.optString("due") }
        sorted.forEach { o ->
            val done=o.optBoolean("done"); if(!done){pending++;if(o.optString("due")<today)late++}
            val card=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(14),dp(12),dp(14),dp(12)); setBackgroundColor(Color.WHITE) }
            val title=TextView(this).apply { text="${o.optString("bank")} · ${NumberFormat.getNumberInstance(Locale("fa","IR")).format(o.optLong("amount"))} تومان"; textSize=16f; setTextColor(green); gravity=Gravity.RIGHT }
            val details=TextView(this).apply { text="${o.optString("kind")} | سررسید: ${o.optString("due")}\n${o.optString("person")} ${if(o.optString("number").isNotBlank()) "| شماره: ${o.optString("number")}" else ""}"; textSize=12f; setTextColor(Color.DKGRAY); gravity=Gravity.RIGHT; setPadding(0,dp(6),0,dp(6)) }
            val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.RIGHT }
            val toggle=Button(this).apply { text=if(done) "بازگرداندن" else "تسویه شد"; textSize=11f; setOnClickListener { o.put("done",!done); save(a); if(!done) ReminderScheduler.cancelAll(this@MainActivity,o.optString("id")) else ReminderScheduler.schedule(this@MainActivity,o.optString("id"),o.optString("bank"),o.optLong("amount"),o.optString("due")) } }
            val delete=Button(this).apply { text="حذف"; textSize=11f; setOnClickListener { AlertDialog.Builder(this@MainActivity).setMessage("این چک حذف شود؟").setNegativeButton("خیر",null).setPositiveButton("بله") { _,_ -> ReminderScheduler.cancelAll(this@MainActivity,o.optString("id")); val n=JSONArray(); for(i in 0 until a.length()) if(a.getJSONObject(i).optString("id")!=o.optString("id")) n.put(a.getJSONObject(i)); save(n) }.show() } }
            row.addView(toggle); row.addView(delete); card.addView(title); card.addView(details); card.addView(row)
            list.addView(card,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(9) })
        }
        findViewById<TextView>(1001).text="تعداد: ${a.length()}   |   در انتظار: $pending   |   سررسید گذشته: $late"
        if(a.length()==0) list.addView(TextView(this).apply { text="هنوز چکی ثبت نکرده‌اید."; gravity=Gravity.CENTER; setPadding(0,dp(28),0,dp(28)); setTextColor(Color.GRAY) })
    }

    private fun exportData() {
        val intent=Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type="application/json"; putExtra(Intent.EXTRA_TITLE,"daftar-check-backup.json") }
        startActivityForResult(intent,77)
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) { super.onActivityResult(requestCode,resultCode,data); if(requestCode==77 && resultCode== RESULT_OK && data?.data!=null) { contentResolver.openOutputStream(data.data!!)?.use { it.write(checks().toString(2).toByteArray()) }; Toast.makeText(this,"فایل پشتیبان ذخیره شد",Toast.LENGTH_SHORT).show() } }
}

object ReminderScheduler {
    fun schedule(context: Context,id:String,bank:String,amount:Long,due:String) {
        try {
            val sdf=SimpleDateFormat("yyyy-MM-dd",Locale.US); val date=sdf.parse(due) ?: return
            val cal=Calendar.getInstance().apply { time=date; set(Calendar.HOUR_OF_DAY,9); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0) }
            val base=cal.timeInMillis
            for(offset in intArrayOf(1,0)) { val at=base-offset*24L*60*60*1000; if(at<=System.currentTimeMillis()) continue
                val intent=Intent(context,ReminderReceiver::class.java).putExtra("id",id).putExtra("bank",bank).putExtra("amount",amount).putExtra("due",due).putExtra("offset",offset)
                val pi=PendingIntent.getBroadcast(context,(id+offset).hashCode(),intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val am=context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                if(Build.VERSION.SDK_INT>=31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)
                else if(Build.VERSION.SDK_INT>=23) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi) else am.setExact(AlarmManager.RTC_WAKEUP,at,pi)
            }
        } catch (_: Exception) { }
    }
    fun cancelAll(context:Context,id:String) { val am=context.getSystemService(Context.ALARM_SERVICE) as AlarmManager; for(offset in intArrayOf(0,1)){ val i=Intent(context,ReminderReceiver::class.java); val p=PendingIntent.getBroadcast(context,(id+offset).hashCode(),i,PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE); if(p!=null) am.cancel(p) } }
}

class ReminderReceiver: BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val offset=intent.getIntExtra("offset",0); val title=if(offset==1) "یادآوری چک؛ فردا سررسید است" else "یادآوری چک؛ امروز سررسید است"
        val text="${intent.getStringExtra("bank")} · ${NumberFormat.getNumberInstance(Locale("fa","IR")).format(intent.getLongExtra("amount",0))} تومان · ${intent.getStringExtra("due")}"
        val n=Notification.Builder(context,"check_due").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true).build()
        val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if(Build.VERSION.SDK_INT<33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) manager.notify((intent.getStringExtra("id")+offset).hashCode(),n)
    }
}
class BootReceiver: BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val p=context.getSharedPreferences("checks",Context.MODE_PRIVATE); val a=try{JSONArray(p.getString("items","[]"))}catch(_:Exception){JSONArray()}
        for(i in 0 until a.length()) { val o=a.optJSONObject(i)?:continue; if(!o.optBoolean("done")) ReminderScheduler.schedule(context,o.optString("id"),o.optString("bank"),o.optLong("amount"),o.optString("due")) }
    }
}
