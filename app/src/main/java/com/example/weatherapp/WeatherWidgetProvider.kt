package com.example.weatherapp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import android.widget.RemoteViews
import androidx.work.*
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

open class WeatherWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context,manager: AppWidgetManager,ids: IntArray) {
        ids.forEach { WeatherWidgetStore.register(context,it) }
        WeatherWidgets.restore(context)
        WeatherWidgets.refresh(context,false)
    }
    override fun onAppWidgetOptionsChanged(context: Context,manager: AppWidgetManager,id: Int,options: Bundle) {
        WeatherWidgets.render(context)
    }
    override fun onDeleted(context: Context,ids: IntArray) {
        ids.forEach{WeatherWidgetStore.delete(context,it)}
        WeatherWidgets.schedule(context)
    }
    override fun onDisabled(context: Context) {WeatherWidgets.schedule(context)}
    override fun onReceive(context: Context,intent: Intent) {
        super.onReceive(context,intent)
        if(intent.action==WeatherWidgets.ACTION_REFRESH) {
            // Explicit immutable PendingIntent targets our non-exported refresh receiver.
            WeatherWidgets.refresh(context,true)
        }
        if(intent.action==AppWidgetManager.ACTION_APPWIDGET_RESTORED) {
            val old=(intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS) ?: intArrayOf())
            val fresh=(intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS) ?: intArrayOf())
            old.zip(fresh).forEach{(a,b)->
                if(WeatherWidgetStore.isConfigured(context,a)) WeatherWidgetStore.setCity(context,b,WeatherWidgetStore.city(context,a))
                else WeatherWidgetStore.register(context,b)
                WeatherWidgetStore.copyExtras(context,a,b)
                WeatherWidgetStore.delete(context,a)
            }
            WeatherWidgets.restore(context)
        }
    }
}
class WeatherCompactWidget: WeatherWidgetProvider()
class WeatherSquareWidget: WeatherWidgetProvider()
class WeatherWideWidget: WeatherWidgetProvider()
class WeatherLargeWidget: WeatherWidgetProvider()
class WeatherWeeklyWidget: WeatherWidgetProvider()
class WeatherClockHourlyWidget: WeatherWidgetProvider()
class WeatherClockWeeklyWidget: WeatherWidgetProvider()
class WeatherAirWidget: WeatherWidgetProvider()
class WeatherRainWidget: WeatherWidgetProvider()
class WeatherRainTrendWidget: WeatherWidgetProvider()
class WeatherCitiesWidget: WeatherWidgetProvider()
class WeatherDailySummaryWidget: WeatherWidgetProvider()

internal object WeatherWidgets {
    const val ACTION_REFRESH="com.example.weatherapp.WIDGET_REFRESH"
    private const val PERIODIC="weather_widget_periodic"
    private const val IMMEDIATE="weather_widget_refresh"
    private val controlThread=Executors.newSingleThreadExecutor {r->Thread(r,"weather-widget-control")}
    private val renderThread=Executors.newSingleThreadExecutor {r->Thread(r,"weather-widget-render")}
    fun render(context: Context) {
        val c=context.applicationContext
        renderThread.execute {WeatherWidgetStore.ids(c).forEach {id ->runCatching{renderOne(c,id)}.onFailure{WeatherWidgetStore.record(c,"组件绘制失败，请检查并恢复");WeatherDiagnostics.event(c,"小组件","桌面绘制失败")}}}
    }
    internal fun views(c: Context,id: Int,kind: String,width: Int,height: Int,maxPixels: Int=Int.MAX_VALUE): RemoteViews {
        val configured=WeatherWidgetStore.isConfigured(c,id)
        val city=WeatherWidgetStore.city(c,id)
        val data=city?.let{WeatherWidgetData.load(c,it)}
        val showClock = configured && WeatherClockWidget.supports(kind)
        val open=activity(c,id,if(configured) MainActivity::class.java else WeatherWidgetActivity::class.java,if(configured) "open" else "edit")
        return RemoteViews(c.packageName,R.layout.weather_widget).apply {
            setViewVisibility(R.id.widgetLoading,if(configured) android.view.View.GONE else android.view.View.VISIBLE)
            setImageViewBitmap(R.id.widgetImage,if(configured) WeatherWidgetRenderer.renderWidget(c,kind,width,height,city,data,if(kind=="cities") WeatherWidgetStore.cities(c,id).map{it to WeatherWidgetData.load(c,it)} else emptyList(), clockOverlay=showClock,maxPixels=maxPixels)
                else WeatherWidgetRenderer.renderPlaceholder(c,width,height,maxPixels))
            setTextViewText(R.id.widgetLoading,"点击设置城市")
            setContentDescription(R.id.widgetImage,if(configured) WeatherWidgetRenderer.description(c,city,data) else "尚未设置城市，点击编辑")
            // Draw the timestamp with the card so it uses the same coordinate transform.
            setViewVisibility(R.id.widgetEditArea, android.view.View.GONE)
            val density=c.resources.displayMetrics.density
            setViewVisibility(R.id.widgetClock, if (showClock) android.view.View.VISIBLE else android.view.View.GONE)
            if (showClock) {
                val clock = WeatherClockWidget.layout(width, height)
                setTextViewTextSize(R.id.widgetClock, android.util.TypedValue.COMPLEX_UNIT_DIP, clock.size)
                setViewPadding(R.id.widgetClock, (clock.inset * density).toInt(), (clock.top * density).toInt(), 0, 0)
                setOnClickPendingIntent(R.id.widgetClock, open)
            }
            if(WeatherInfoWidgetRenderer.supports(kind)) {
                setViewVisibility(R.id.widgetEditArea,android.view.View.GONE)
                setContentDescription(R.id.widgetImage,WeatherInfoWidgetRenderer.description(c,kind,data,
                    if(kind=="cities") WeatherWidgetStore.cities(c,id).map{it to WeatherWidgetData.load(c,it)} else emptyList()))
            }
            setOnClickPendingIntent(R.id.widgetImage,open)
            setOnClickPendingIntent(R.id.widgetLoading,open)
            setOnClickPendingIntent(R.id.widgetEditArea,open)
        }
    }
    private fun activity(c: Context,id: Int,clazz: Class<*>,path: String): PendingIntent {
        val i=Intent(c,clazz).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).setData(Uri.parse("yunsong-widget://$path/$id"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(c,id,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun renderOne(c: Context,id: Int) {
        val m=AppWidgetManager.getInstance(c)
        val info=m.getAppWidgetInfo(id) ?: return
        val kind=WeatherWidgetCatalog.kind(c,info)
        m.updateAppWidget(id, compatibleViews(c, id, kind, m.getAppWidgetOptions(id)))
    }

    internal fun compatibleViews(c: Context, id: Int, kind: String, options: Bundle): RemoteViews {
        val layout = WeatherWidgetSizing.resolve(options, kind)
        val maxPixels = WeatherWidgetSizing.bitmapBudget(c.resources.displayMetrics, layout.variantCount)
        fun render(size: WeatherWidgetSizing.Size) = views(c, id, kind, size.width, size.height, maxPixels)
        if (WeatherDiagnostics.activeSession(c) != 0L) {
            val sizes = layout.exact.map(WeatherWidgetSizing::renderSize).ifEmpty {
                listOf(layout.portrait, layout.landscape).distinct()
            }
            val details = JSONArray()
            sizes.forEach { size ->
                val w = size.width.coerceIn(120, 600).toFloat()
                val h = size.height.coerceIn(64, 700).toFloat()
                val scale = WeatherWidgetSizing.bitmapScale(w, h, c.resources.displayMetrics.density, maxPixels)
                details.put(JSONObject()
                    .put("width_dp", size.width).put("height_dp", size.height)
                    .put("bitmap_width_px", kotlin.math.round(w * scale).toInt())
                    .put("bitmap_height_px", kotlin.math.round(h * scale).toInt()))
            }
            WeatherDiagnostics.event(c, "小组件", "桌面布局尺寸", JSONObject()
                .put("template", kind).put("sizes", details).put("sizing", if (layout.exact.isEmpty()) "orientation" else "exact")
                .put("scale_type", "fitCenter").put("original_artwork", WeatherWidgetArtwork.isBundled(c)))
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && layout.exact.isNotEmpty()) {
            RemoteViews(layout.exact.associateWith { render(WeatherWidgetSizing.renderSize(it)) })
        } else {
            val portrait = render(layout.portrait)
            if (layout.landscape == layout.portrait) portrait else RemoteViews(render(layout.landscape), portrait)
        }
    }

    fun schedule(c: Context) {
        WeatherWidgetRecoveryAlarm.schedule(c)
        WeatherWidgetCalendarAlarm.schedule(c)
        val m=WorkManager.getInstance(c)
        if(WeatherWidgetStore.ids(c).isEmpty()) {
            listOf(PERIODIC,IMMEDIATE,"${IMMEDIATE}_manual").forEach{m.cancelUniqueWork(it)}
            return
        }
        m.enqueueUniquePeriodicWork(PERIODIC,ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WeatherWidgetWorker>(30,TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,10,TimeUnit.MINUTES).addTag("weather_widget").build())
    }
    fun restore(c: Context) {schedule(c);render(c)}
    fun refresh(c: Context,manual: Boolean) {
        if(WeatherWidgetStore.ids(c).isEmpty()) return
        recordRefreshing(c)
        val b=OneTimeWorkRequestBuilder<WeatherWidgetWorker>().setInputData(workDataOf("manual" to manual))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,10,TimeUnit.MINUTES).addTag("weather_widget")
        if(manual && android.os.Build.VERSION.SDK_INT>=31) b.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        val name=if(manual) "${IMMEDIATE}_manual" else IMMEDIATE
        val request=b.build()
        controlThread.execute {
            if(WeatherWidgetStore.ids(c).isEmpty()) return@execute
            val manager=WorkManager.getInstance(c)
            val retryWaiting=manual && runCatching {
                manager.getWorkInfosForUniqueWork(name).get(5,TimeUnit.SECONDS).any{
                    it.state==WorkInfo.State.ENQUEUED && it.runAttemptCount>0
                }
            }.getOrDefault(false)
            manager.enqueueUniqueWork(name,if(retryWaiting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,request)
        }
    }
    private fun recordRefreshing(c: Context) {WeatherWidgetStore.record(c,"等待联网刷新");render(c)}
}
class WeatherWidgetWorker(c: Context,p: WorkerParameters): CoroutineWorker(c,p) {
    override suspend fun doWork(): Result {
        val c=applicationContext
        WeatherReminderRecovery.repair(c)
        val cities=WeatherWidgetStore.ids(c).flatMap{ id -> if(AppWidgetManager.getInstance(c).getAppWidgetInfo(id)?.let{WeatherWidgetCatalog.kind(c,it)}=="cities") WeatherWidgetStore.cities(c,id) else listOfNotNull(WeatherWidgetStore.city(c,id)) }.distinctBy{"${it.lat},${it.lng}"}
        if(WeatherWidgetStore.ids(c).isEmpty()) return Result.success()
        if(cities.isEmpty()) {WeatherWidgetStore.record(c,"请先在 App 添加城市");WeatherWidgets.render(c);return Result.success()}
        val epoch=WeatherWidgetPolicy.sourceKey(c)
        var failed=false
        for(city in cities) {
            if(isStopped || epoch!=WeatherWidgetPolicy.sourceKey(c)) {WeatherWidgets.render(c);return Result.success()}
            val data=WeatherWidgetData.load(c,city)
            if(!inputData.getBoolean("manual",false) && data!=null && !WeatherWidgetPolicy.stale(data.observed,data.saved,System.currentTimeMillis())) continue
            // Shared weather/cache path. Optional alert delivery must not turn a successful weather refresh into a retry.
            val result=WeatherBackgroundRefresh.refresh(c,city,publishRisk=false)
            if(result!=RefreshOutcome.SUCCESS) failed=true
        }
        WeatherDiagnostics.event(c, "小组件", if(failed) "天气刷新失败，保留上次数据" else "天气刷新完成")
        WeatherWidgetStore.record(c,if(failed) "刷新未成功，保留上次数据，稍后重试" else "刷新完成")
        WeatherWidgets.render(c)
        WeatherCityStore.currentLocationCity(c)?.let { WeatherReminderPreparation.prepareFromCache(c,it) }
        return if(failed && runAttemptCount<3) Result.retry() else Result.success()
    }
}
