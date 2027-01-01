package com.healthypack

import android.app.*
import android.health.connect.*
import android.health.connect.datatypes.StepsRecord
import android.os.OutcomeReceiver
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.*
import android.view.*
import android.widget.*
import java.time.*
import java.util.Locale
import kotlin.math.*

class MainActivity:Activity(){
    private var imported=emptyList<CatalogItem>()
    private val catalogFile by lazy { android.util.AtomicFile(java.io.File(filesDir,"catalog.json")) }
    val db by lazy { Diary(this) }
    val prefs by lazy { getSharedPreferences("settings",0) }
    val font by lazy { Typeface.createFromAsset(assets,"vazir.ttf") }
    val names=listOf("کالری","پروتئین","کربوهیدرات","چربی","فیبر","قدم‌ها")
    val symbols=listOf("🔥","💪","🌾","💧","🌿","👟")
    val colors=listOf("#FF6815","#0687F8","#F6A300","#9945F6","#08AF61","#09B766").map(Color::parseColor)
    val orange=colors[0]
    val ink=Color.parseColor("#191E2B")
    val gray=Color.parseColor("#626C80")
    val light=Color.parseColor("#F5F6F9")
    val white=Color.WHITE
    var day=trackingDay()
    var trends=false
    var training=false
    var nutrition=false
    var metric=0
    val days get()=week(day)
    val goals get()=prefs.dailyGoals()
    val fa=Locale.forLanguageTag("fa-IR-u-ca-persian")
    fun date(d:LocalDate,pattern:String="EEEE، d MMMM yyyy")=
        android.icu.text.SimpleDateFormat(pattern,fa).format(java.util.Date.from(d.atTime(12,0).atZone(ZoneId.systemDefault()).toInstant()))
    private val formatter=java.text.DecimalFormat("#,##0.#",java.text.DecimalFormatSymbols(fa))
    fun fmt(n:Number)=formatter.format(n)
    fun dp(n:Int)=(n*resources.displayMetrics.density).roundToInt()
    fun tint(c:Int,alpha:Int=24)=Color.argb(alpha,Color.red(c),Color.green(c),Color.blue(c))
    fun shape(c:Int,r:Int=18,end:Int=c)=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(c,end)).apply{cornerRadius=dp(r).toFloat()}
    fun panel(row:Boolean=false,c:Int=0,p:Int=0,r:Int=18,shadow:Int=0)=LinearLayout(this).apply{
        orientation=if(row) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        clipChildren=false;clipToPadding=false
        gravity=Gravity.CENTER_VERTICAL
        layoutDirection=View.LAYOUT_DIRECTION_RTL
        background=shape(c,r)
        if(shadow>0){
            (background as GradientDrawable).setStroke(dp(1),Color.rgb(235,238,244))
            elevation=dp(1).toFloat()
            outlineSpotShadowColor=tint(gray,55)
            outlineAmbientShadowColor=tint(gray,48)
        }
        setPadding(dp(p),dp(p),dp(p),dp(p))
    }
    fun card(row:Boolean=false,p:Int=12)=panel(row,white,p,19,3)
    fun <T:View> LinearLayout.put(v:T,w:Int=-1,h:Int=-2,gap:Int=0):T{
        val horizontal=orientation==LinearLayout.HORIZONTAL
        addView(v,LinearLayout.LayoutParams(if(w>0)dp(w) else w,if(h>0)dp(h) else h,if(w==0)1f else 0f).apply{
            if(horizontal)marginStart=dp(gap) else topMargin=dp(gap)
        })
        return v
    }
    fun label(s:String,size:Int=14,c:Int=ink,b:Boolean=true,center:Boolean=true)=TextView(this).apply{
        typeface=Typeface.create(font,if(b) 800 else 500,false)
        text=s;textSize=size.toFloat();setTextColor(c)
        gravity=if(center) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL
        textDirection=View.TEXT_DIRECTION_RTL
        includeFontPadding=false
        maxLines=1
        setAutoSizeTextTypeUniformWithConfiguration(8,size,1,android.util.TypedValue.COMPLEX_UNIT_SP)
    }
    fun icon(key:String,color:Int?,size:Int)=ImageView(this).apply{
        setImageResource(resources.getIdentifier(key,"drawable",packageName))
        if(color!=null)setColorFilter(color)
        scaleType=ImageView.ScaleType.CENTER_INSIDE
        val pad=dp(if(size==24)12 else 2)
        setPadding(pad,pad,pad,pad)
    }
    fun action(s:String,fn:()->Unit)=label(s,15,white).apply{
        background=shape(orange,16,Color.parseColor("#FF5100"))
        feedback()
        setOnClickListener{fn()}
    }
    private lateinit var pages:PageHost
    private lateinit var tabs:TabStrip
    private var activeTab=-1
    private val daily=Counters()
    private val weekly=Counters()
    private val stepsCount=Counters()
    private val bodyStats=Counters()
    internal val exerciseCount=Counters()
    private var lastMetric=-1
    private var lastDay:LocalDate?=null
    private var mealRows=emptyMap<Long,Entry>()

    private fun createShell(){
        val root=panel(c=Color.rgb(251,252,254))
        root.setOnApplyWindowInsetsListener{v,i->
            val safe=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);i
        }
        pages=PageHost(this)
        root.addView(pages,LinearLayout.LayoutParams(-1,0,1f))
        val dock=root.put(panel(true,p=16))
        tabs=dock.put(TabStrip(this,tint(orange,36)).apply{
            layoutDirection=View.LAYOUT_DIRECTION_RTL
            setPadding(dp(5),dp(5),dp(5),dp(5))
            background=shape(white,40).apply{setStroke(dp(1),tint(gray,22))}
            elevation=dp(1).toFloat()
        },0,68)
        listOf("home" to "امروز","bowl" to "تغذیه","gym" to "تمرین","trend" to "روند").forEachIndexed{i,(key,name)->
            val tab=tabs.put(panel(),0,-1)
            tab.put(icon(key,gray,23),h=29)
            tab.put(label(name,14,gray),h=24)
            tab.setOnClickListener{
                if(i==activeTab && i!=3)return@setOnClickListener
                training=i==2
                if(i==3)reportEnd=trackingDay()
                trends=i==3
                nutrition=i==1
                render()
            }
        }
        dock.put(label("🍌",28,white).apply{
            background=shape(Color.rgb(255,154,22),40,Color.rgb(255,71,0))
            elevation=dp(1).toFloat();contentDescription="ثبت غذا"
            setOnClickListener{search()}
        },68,68,12)
        setContentView(root)
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        Thread {
            val loaded=runCatching{parseCatalog(catalogFile.readFully().decodeToString())}.getOrNull()
            if(loaded!=null)runOnUiThread{
                if(!isDestroyed && imported.isEmpty()){
                    imported=loaded
                    refreshFoodList?.invoke()
                }
            }
        }.start()
        state?.let{day=LocalDate.parse(it.getString("day"));training=it.getBoolean("training");nutrition=it.getBoolean("tab");metric=it.getInt("metric")}
        createShell()
        if(!openWidget(intent)){
            render()
            if(state==null)receiveScale(intent)
        }
        window.insetsController?.setSystemBarsAppearance(24,24)
    }

    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent)
        if(!openWidget(intent))receiveScale(intent)
    }

    private fun receiveScale(source:Intent){
        if(!source.isNewScaleShare())return
        setIntent(Intent(this,MainActivity::class.java).setAction(Intent.ACTION_MAIN))
        val uri=source.sharedScaleUri()
        if(uri==null)message("یک فایل CSV ترازو را به اشتراک بگذارید.")
        else importScaleFile(uri,shared=true)
    }

    private fun openWidget(source:Intent):Boolean{
        val add=source.action==TodayWidget.ADD_FOOD
        if(!add && source.action!=TodayWidget.SHOW_TODAY)return false
        if(source.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY!=0)return false
        // Consume the shortcut once, including when the existing task was on another date.
        setIntent(Intent(this,MainActivity::class.java).setAction(Intent.ACTION_MAIN))
        day=trackingDay()
        training=false;nutrition=false;trends=false
        render()
        if(add)search()
        return true
    }

    private fun dataChanged(){
        render()
        TodayWidget.refresh(this)
    }
    override fun onSaveInstanceState(out:Bundle){
        super.onSaveInstanceState(out)
        out.putString("day",day.toString());out.putBoolean("training",training);out.putBoolean("tab",nutrition);out.putInt("metric",metric)
    }
    private var updateSteps:()->Unit={}
    private var stepsRequest=0
    private var lastSteps:Pair<LocalDate,Long>?=null
    private val rolloverHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private var lastToday=trackingDay()
    private val rollover=object:Runnable{
        override fun run(){
            val now=ZonedDateTime.now()
            val current=trackingDay(now.toLocalDateTime())
            if(current!=lastToday){
                if(day==lastToday)day=current
                if(reportEnd==lastToday)reportEnd=current
                lastToday=current
                dataChanged()
            }
            val next=current.plusDays(1).atTime(dayStart).atZone(now.zone)
            rolloverHandler.postDelayed(this,Duration.between(now,next).toMillis().coerceAtLeast(1))
        }
    }
    override fun onPause(){
        rolloverHandler.removeCallbacks(rollover)
        super.onPause()
    }
    override fun onResume(){
        super.onResume()
        rollover.run()
        updateSteps()
    }
    private fun connectSteps(manual:Int){
        val options=if(canReadSteps()) "تازه‌سازی قدم‌ها" else "اتصال به Health Connect"
        val offerBackground=canReadSteps() && TodayWidget.installed(this) &&
            checkSelfPermission(backgroundSteps)!=0 &&
            runCatching{packageManager.getPermissionInfo(backgroundSteps,0)}.isSuccess
        val hint=if(offerBackground)"\nبرای تازه شدن قدم‌های ویجت وقتی برنامه بسته است، دسترسی پس‌زمینه را فعال کنید." else ""
        val dialog=AlertDialog.Builder(this).setTitle("قدم‌های روز")
            .setMessage("مجموع قدم‌های روز از Health Connect خوانده می‌شود. برنامهٔ سلامتی گوشی باید قدم‌ها را آنجا ذخیره کند. اگر داده‌ای نبود، عدد دستی نمایش داده می‌شود."+hint)
            .setPositiveButton(options){_,_->
                if(canReadSteps())updateSteps() else requestPermissions(arrayOf(readSteps),91)
            }.setNegativeButton("ثبت دستی"){_,_->stepDialog(manual)}
        if(offerBackground)dialog.setNeutralButton("دسترسی پس‌زمینه"){_,_->requestPermissions(arrayOf(backgroundSteps),93)}
        dialog.show()
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==93){
            if(checkSelfPermission(backgroundSteps)==0)updateSteps()
            else message("ویجت آخرین قدم‌های موجود امروز را نشان می‌دهد.")
        }
        if(code==92){pendingExport?.invoke();pendingExport=null}
        if(code==91){
            if(canReadSteps())updateSteps() else message("دسترسی خواندن قدم‌ها داده نشد")
        }
    }
    fun choose(d:LocalDate){day=d;render()}
    fun render(){
        stepsRequest++
        updateSteps={}
        val nextTab=if(trends)3 else if(training)2 else if(nutrition)1 else 0
        val previous=activeTab
        val switching=previous!=nextTab
        val offset=if(switching)0 else pages.current?.scrollY?:0
        if(switching){
            activeTab=nextTab
            tabs.select(nextTab)
            for(i in 0 until tabs.childCount){
                val tab=tabs.getChildAt(i) as LinearLayout
                val color=if(i==nextTab)orange else gray
                tab.isSelected=i==nextTab
                (tab.getChildAt(0) as ImageView).setColorFilter(color)
                (tab.getChildAt(1) as TextView).setTextColor(color)
            }
            daily.clear();weekly.clear();bodyStats.clear();stepsCount.clear();exerciseCount.clear()
            mealRows=emptyMap()
            lastMetric=-1
        }
        val scroll=object:ScrollView(this){
            private var first=true
            override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
                super.onLayout(changed,l,t,r,b)
                if(first && offset>0)scrollTo(0,offset)
                first=false
            }
        }.apply{id=android.R.id.custom}
        val page=panel(p=16)
        scroll.addView(page)
        val head=page.put(panel(true))
        val title=head.put(panel(),0)
        title.put(label(if(trends)"روند  📈" else if(training)"تمرین  🏋️" else if(nutrition)"تغذیه  🍴" else "امروز  📊",26,center=false),h=40)
        title.put(label(date(day),15,gray,center=false),h=26)
        title.setOnClickListener{choose(trackingDay())}
        if(!nutrition && !trends && !training){
            head.put(label("☀",24,orange).apply{
                background=shape(white).apply{setStroke(dp(1),tint(gray,32))}
                contentDescription="آب‌وهوای ساعتی تجریش در Weather Channel"
                setOnClickListener{
                    val intent=Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://weather.com/ir/tehran/tehran/locality/tajrish/hourbyhour"))
                    try{startActivity(intent)}catch(_:ActivityNotFoundException){message("مرورگری برای باز کردن آب‌وهوا پیدا نشد")}
                }
            },48,48,8)
        }
        head.put(icon("gear",ink,24).apply{background=shape(white).apply{setStroke(dp(1),tint(gray,32))};contentDescription="تنظیمات";setOnClickListener{settings()}},48,48,12)
        val records=db.reportEntries(days)
        val today=records.filter{it.reportDay==day}
        val sums=List(5){i->today.sumOf{it.totals[i]}}
        if(trends) page.trendsPage() else if(training) workoutPage(page) else if(nutrition) page.details(records,today,sums) else page.dashboard(sums)
        lastDay=day
        // Tabs are ordered from right to left. A refresh within the same tab stays put.
        pages.show(scroll,previous.compareTo(nextTab))
        if(previous<0){
            // Even an empty day gets a short entrance. No timer gates the data or taps.
            val rise=dp(14)
            Motion().play(page,500){t->
                for(i in 0 until page.childCount){
                    val delay=.28f*i/page.childCount
                    val f=((t-delay)/(1f-delay)).coerceIn(0f,1f)
                    page.getChildAt(i).apply{alpha=f;translationY=rise*(1-f)}
                }
            }
        }
    }
    fun LinearLayout.calendar(){
        val controls=put(panel(true),gap=4)
        listOf("هفته قبل","امروز","هفته بعد").forEachIndexed{i,s->
            controls.put(label(s,12,if(i==1)orange else gray),0,40).setOnClickListener{choose(if(i==1)trackingDay() else day.plusWeeks(i-1L))}
        }
        val row=put(panel(true))
        days.forEachIndexed{i,d->
            val active=d==day
            val cell=row.put(panel(),0,gap=if(i==0)0 else 4)
            val box=cell.put(panel(c=if(active)orange else light,p=3,r=14))
            val c=if(active)white else ink
            box.put(label(date(d,"EEEE"),10,c),h=21)
            box.put(label(date(d,"d"),18,c),h=27)
            if(active && lastDay!=null && lastDay!=day)box.enter(y=dp(4).toFloat(),millis=180)
            cell.feedback()
            cell.setOnClickListener{choose(d)}
        }
    }
    private val trendNames=listOf("وزن (کیلوگرم)","چربی بدن (٪)","عضله (٪)","پروتئین بدن (٪)","استخوان (٪)","BMI", "سوخت‌وساز پایه (کالری)","آب بدن (٪)","توده بدون چربی (کیلوگرم)","AMR (کالری)","چربی زیرپوستی (کیلوگرم)","عضله اسکلتی (کیلوگرم)","شاخص چربی احشایی", "قدم‌ها", "کالری مصرفی", "پروتئین مصرفی (گرم)", "کربوهیدرات (گرم)", "چربی مصرفی (گرم)", "فیبر (گرم)","تمرین")
    private val selectedLines=linkedSetOf(0)
    private var reportEnd=trackingDay()
    private val lineColors=listOf("#1266CF","#E65B10","#039574","#9B43BF","#C48B00","#405973","#CC3677","#008FAB","#5B56CC","#AD5628","#A73544","#3D841A","#643F33","#0C9361","#F16B0D","#0081CA","#BF8500","#903BAD","#168733","#1762BA").map(Color::parseColor)
    private val shortNames=listOf("وزن","چربی بدن","عضله","پروتئین بدن","استخوان","BMI","متابولیسم پایه","آب بدن","بدون چربی","AMR","چربی زیرپوستی","عضله اسکلتی","چربی احشایی","قدم‌ها","کالری","پروتئین","کربوهیدرات","چربی غذا","فیبر","تمرین")
    fun LinearLayout.trendsPage(){
        val trainingBook=workouts()
        val trained=trainingBook.logs.map{it.day}.toSet()
        val controls=put(card(p=10),gap=8)
        val chart=put(card(p=10),gap=12)
        val header=chart.put(panel(true))
        val period=header.put(label("",14,center=false),0,40)
        val now=header.put(label("امروز",13,orange),55,40)
        val today=trackingDay()
        val data=mutableMapOf<LocalDate,Array<Double?>>()
        val labels=mutableMapOf<LocalDate,String>()
        val fetchedSteps=mutableSetOf<LocalDate>()
        var focus=reportEnd
        var refreshSteps:()->Unit={}
        val details=put(card(),gap=10)
        val readings=mutableMapOf<Int,Counters>()
        fun showValues(){
            details.removeAllViews()
            details.put(label(date(focus),15,center=false),h=32)
            selectedLines.forEach{i->
                val row=details.put(panel(true))
                row.put(label(trendNames[i],14,lineColors[i],center=false),0,35)
                val value=row.put(label("—",16,lineColors[i]),100,35)
                val n=data[focus]?.get(i)
                if(i==19){
                    value.text=when{
                        focus in trained->"تمرین کردم"
                        trainingBook.active(focus)==null->"بدون برنامه"
                        trainingBook.active(focus)?.on(focus)?.isEmpty()==true->"استراحت"
                        else->"ثبت نشده"
                    }
                }else if(n!=null){
                    val target=doubleArrayOf(n)
                    readings.getOrPut(i){Counters()}.update(value,target,260,target){v->
                        value.display(fmt(if(i==13)v[0].roundToLong() else v[0]))
                    }
                }else readings.remove(i)?.clear()
            }
        }
        val display=chart.put(object:View(this@MainActivity){
            private val fling=OverScroller(context)
            private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                textSize=dp(11).toFloat();typeface=font;textAlign=Paint.Align.CENTER
            }
            private val density=resources.displayMetrics.density
            private val workoutBar=ChartBar(lineColors[19],density)
            private val workoutBackdrop=ChartBar(lineColors[19],density,muted=true)
            private val rest=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=tint(gray,140)}
            private val lines=mutableMapOf<Int,ChartLine>()
            private val levels=FloatArray(13)
            private var offset=0f
            private val stride get()=width/10f
            private val limit get()=stride*36525
            private var loading=false
            private val traces=mutableMapOf<Int,Motion>()
            private val progress=mutableMapOf<Int,Float>()
            private val focusMotion=Motion()
            private val chartView=this
            private var focusOffset=0f

            fun reveal(i:Int){
                if(i !in selectedLines){
                    traces.remove(i)?.stop()
                    progress.remove(i)
                }else if(i !in progress && (0L..9L).any{data[reportEnd.minusDays(it)]?.get(i)!=null}){
                    traces.getOrPut(i){Motion()}.play(this,500){t->
                        progress[i]=t
                        invalidate()
                    }
                }
                invalidate()
            }
            private fun finishDrawing(){
                traces.forEach{(i,motion)->motion.stop();progress[i]=1f}
                focusMotion.stop()
                focusOffset=0f
                invalidate()
            }
            private val settled=Runnable{
                if(focus !in reportEnd.minusDays(9)..reportEnd)focus=reportEnd
                showValues()
                refreshSteps()
                invalidate()
            }
            private fun preload(){
                if(loading || (data.containsKey(reportEnd.minusDays(20)) &&
                    data.containsKey(minOf(today,reportEnd.plusDays(10)))))return
                val end=minOf(today,reportEnd.plusDays(30))
                val dates=List(91){end.minusDays(it.toLong())}
                loading=true
                Thread{
                    val entries=db.reportEntries(dates.asReversed()).groupBy{it.reportDay}
                    val scales=db.scaleRows(dates.last(),end)
                    val chunk=dates.associateWith{d->
                        val row=scales[d]?.split(',')
                        val v=arrayOfNulls<Double>(trendNames.size)
                        for(i in 0..12)v[i]=row?.getOrNull(i+1)?.filter{it.isDigit() || it=='.' || it=='-'}?.toDoubleOrNull()
                        v[13]=prefs.getLong("healthSteps$d",prefs.getInt("steps$d",-1).toLong()).takeIf{it>=0}?.toDouble()
                        v[19]=if(d in trained)1.0 else if(trainingBook.active(d)!=null)0.0 else null
                        for(i in 0..4)v[14+i]=entries[d]?.sumOf{it.totals[i]}
                        v
                    }
                    post{
                        loading=false
                        if(isAttachedToWindow){
                            chunk.forEach{(d,v)->data[d]?.get(13)?.let{v[13]=it};data[d]=v}
                            preload()
                            if(fling.isFinished){
                                selectedLines.forEach{reveal(it)}
                                showValues()
                            }
                            invalidate()
                        }
                    }
                }.start()
            }
            private fun moveTo(pixels:Float,force:Boolean=false){
                offset=pixels.coerceIn(0f,limit)
                val end=today.minusDays((offset/stride).roundToInt().toLong())
                if(end!=reportEnd || force){
                    reportEnd=end
                    period.text=date(end.minusDays(9),"d MMMM")+" تا "+date(end,"d MMMM yyyy")
                    preload()
                }
                removeCallbacks(settled)
                postDelayed(settled,150)
                invalidate()
            }
            override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
                if(w>0)moveTo((today.toEpochDay()-reportEnd.toEpochDay())*stride,true)
            }
            fun returnToday(){
                finishDrawing()
                fling.forceFinished(true)
                focus=today
                if(!android.animation.ValueAnimator.areAnimatorsEnabled() || offset<1f){
                    moveTo(0f,true);showValues();return
                }
                fling.startScroll(offset.roundToInt(),0,-offset.roundToInt(),0,350)
                postInvalidateOnAnimation()
            }
            private val gestures=GestureDetector(context,object:GestureDetector.SimpleOnGestureListener(){
                override fun onDown(e:MotionEvent):Boolean{
                    fling.forceFinished(true)
                    return true
                }
                override fun onScroll(e1:MotionEvent?,e2:MotionEvent,dx:Float,dy:Float):Boolean{
                    finishDrawing()
                    parent.requestDisallowInterceptTouchEvent(true)
                    moveTo(offset-dx)
                    return true
                }
                override fun onFling(e1:MotionEvent?,e2:MotionEvent,vx:Float,vy:Float):Boolean{
                    fling.fling(offset.roundToInt(),0,vx.roundToInt(),0,0,limit.roundToInt(),0,0)
                    postInvalidateOnAnimation()
                    return true
                }
                override fun onSingleTapUp(e:MotionEvent):Boolean{
                    val next=today.minusDays(floor((offset+width-e.x)/stride).toLong().coerceAtLeast(0))
                    val distance=focusOffset+(focus.toEpochDay()-next.toEpochDay())*stride
                    focus=next
                    focusMotion.play(chartView,190){t->
                        focusOffset=distance*(1-t)
                        invalidate()
                    }
                    showValues();invalidate();performClick()
                    return true
                }
            }).apply{setIsLongpressEnabled(false)}
            override fun onTouchEvent(event:MotionEvent):Boolean{
                gestures.onTouchEvent(event)
                return true
            }
            override fun computeScroll(){
                if(fling.computeScrollOffset()){
                    moveTo(fling.currX.toFloat())
                    postInvalidateOnAnimation()
                }
            }
            override fun onDetachedFromWindow(){
                removeCallbacks(settled)
                fling.forceFinished(true)
                super.onDetachedFromWindow()
            }
            override fun performClick():Boolean{super.performClick();return true}
            override fun onDraw(canvas:Canvas){
                val p=paint
                val top=dp(22).toFloat()
                val bottom=height-dp(34).toFloat()
                val daysBack=offset/stride
                val base=floor(daysBack).toInt()
                val dates=List(levels.size){today.minusDays(base+11L-it)}
                fun x(j:Int)=stride*(j-1.5f+daysBack-base)
                p.color=tint(gray,32);p.strokeWidth=1f
                for(k in 0..4){val y=top+(bottom-top)*k/4;canvas.drawLine(0f,y,width.toFloat(),y,p)}
                dates.forEachIndexed{j,d->
                    if(d>today)return@forEachIndexed
                    if(d==focus){
                        p.color=tint(orange,25)
                        canvas.drawRoundRect(x(j)+focusOffset-stride*.45f,0f,x(j)+focusOffset+stride*.45f,height.toFloat(),15f,15f,p)
                    }
                    p.color=if(d==focus)orange else gray
                    canvas.drawText(labels.getOrPut(d){date(d,"d")},x(j),height-dp(10).toFloat(),p)
                }
                var visible=false
                // Give the bar and line markers separate space within the same day's hit area.
                fun hasData(i:Int)=dates.indices.any{j->x(j)>=0 && x(j)<width && data[dates[j]]?.get(i)!=null}
                val mixed=19 in selectedLines && hasData(19) && selectedLines.any{it!=19 && hasData(it)}
                val layout=TrendLayout(stride,density,mixed)
                fun lineX(j:Int)=x(j)+layout.lineOffset
                if(19 in selectedLines){
                    val t=progress[19]?:1f
                    val barWidth=layout.barWidth
                    val bar=if(mixed)workoutBackdrop else workoutBar
                    dates.forEachIndexed{j,d->
                        val trained=data[d]?.get(19)?:return@forEachIndexed
                        val cx=x(j)+layout.barOffset
                        if(x(j)>=0 && x(j)<width)visible=true
                        if(trained==1.0){
                            bar.draw(canvas,cx,barWidth,bottom-(bottom-top)*t,bottom)
                        }else{
                            val half=barWidth*.5f*t
                            canvas.drawRoundRect(cx-half,bottom-2.5f*density,cx+half,bottom,density,density,rest)
                        }
                    }
                }
                selectedLines.forEach{i->
                    if(i==19)return@forEach
                    val series=dates.map{data[it]?.get(i)}
                    val valid=series.filterIndexed{j,_->x(j)>=0 && x(j)<width}.filterNotNull()
                    if(valid.isEmpty())return@forEach
                    visible=true
                    val low=valid.minOrNull()!!
                    val high=valid.maxOrNull()!!
                    val line=lines.getOrPut(i){ChartLine(lineColors[i],density)}
                    val t=progress[i]?:1f
                    canvas.save()
                    if(valid.size>1 && t<1f)canvas.clipRect(0f,0f,width*t,height.toFloat())
                    line.path.rewind()
                    series.forEachIndexed{j,v->
                        if(v!=null){
                            val y=if(low==high)(top+bottom)/2 else bottom-((v-low)/(high-low)).coerceIn(0.0,1.0).toFloat()*(bottom-top)
                            levels[j]=y
                            if(j==0 || series[j-1]==null)line.path.moveTo(lineX(j),y)
                            else line.path.lineTo(lineX(j),y)
                        }
                    }
                    line.draw(canvas)
                    series.forEachIndexed{j,v->
                        if(v!=null){
                            val radius=if(dates[j]==focus)layout.focusRadius else layout.markerRadius
                            line.marker(canvas,lineX(j),levels[j],if(valid.size==1)radius*t else radius)
                        }
                    }
                    canvas.restore()
                }
                if(!visible && !loading){
                    p.color=gray
                    canvas.drawText(if(selectedLines.isEmpty())"یک شاخص انتخاب کنید" else "در این بازه داده‌ای نیست",width/2f,height/2f,p)
                }
            }
        },h=190)
        now.setOnClickListener{display.returnToday()}
        listOf("ترازو" to (0..12),"فعالیت و تغذیه" to (13..19)).forEach{(group,indices)->
            controls.put(label(group,13,gray,center=false),h=26)
            indices.chunked(4).forEach{chunk->
                val row=controls.put(panel(true),gap=5)
                for(k in 0..3){
                    val i=chunk.getOrNull(k)
                    if(i==null){row.put(View(this@MainActivity),0,38,5);continue}
                    val chip=row.put(label(shortNames[i],12),0,38,if(k==0)0 else 5)
                    fun style(){
                        val active=i in selectedLines
                        chip.isSelected=active
                        chip.setTextColor(if(active)white else ink)
                        chip.background=shape(if(active)lineColors[i] else light,14)
                    }
                    style()
                    chip.setOnClickListener{
                        if(!selectedLines.add(i))selectedLines.remove(i)
                        style()
                        chip.enter(y=dp(3).toFloat(),millis=145)
                        display.reveal(i)
                        showValues();refreshSteps()
                    }
                }
            }
        }
        showValues()
        refreshSteps=refresh@{
            if(13 !in selectedLines || !canReadSteps())return@refresh
            val manager=getSystemService(HealthConnectManager::class.java)?:return@refresh
            repeat(10){j->
                val d=reportEnd.minusDays(j.toLong())
                if(!fetchedSteps.add(d))return@repeat
                val zone=ZoneId.systemDefault()
                val range=TimeInstantRangeFilter.Builder().setStartTime(d.atTime(dayStart).atZone(zone).toInstant()).setEndTime(d.plusDays(1).atTime(dayStart).atZone(zone).toInstant()).build()
                val type=StepsRecord.STEPS_COUNT_TOTAL
                val request=AggregateRecordsRequest.Builder<Long>(range).addAggregationType(type).build()
                try{manager.aggregate(request,mainExecutor,object:OutcomeReceiver<AggregateRecordsResponse<Long>,HealthConnectException>{
                    override fun onResult(result:AggregateRecordsResponse<Long>){
                        if(!display.isAttachedToWindow)return
                        result.get(type)?.let{data.getOrPut(d){arrayOfNulls(trendNames.size)}[13]=it.toDouble();display.reveal(13);if(d==focus)showValues()}
                    }
                    override fun onError(error:HealthConnectException){fetchedSteps.remove(d)}
                })}catch(_:RuntimeException){}
            }
        }
    }
    // Keep consumption and targets on the same timeline on both nutrition screens.
    private fun animateNutrition(view:View,s:List<Double>,g:List<Double>,draw:(DoubleArray)->Unit){
        val target=(s+g.take(5)).toDoubleArray()
        val initial=target.copyOf().apply{fill(0.0,0,5)}
        daily.update(view,target,500,initial,draw)
    }

    // In an RTL row the digits grow to the right, away from the fixed caption.
    private fun LinearLayout.counterSlot(widthDp:Int,size:Int,color:Int)=
        put(label("",size,color).apply{gravity=Gravity.END or Gravity.CENTER_VERTICAL},widthDp,-1)

    fun LinearLayout.dashboard(s:List<Double>){
        calendar()
        val g=goals
        val hero=put(panel(true,p=12),h=148,gap=5)
        hero.background=shape(Color.rgb(255,164,45),23,Color.rgb(255,74,0))
        val side=hero.put(panel(),92)
        val left=side.put(label("",28,white),h=43)
        side.put(label("کالری",15,white),h=24)
        val status=side.put(label("",15,white),h=25)
        val gauge=hero.put(object:FrameLayout(this@MainActivity){
            var fraction=0f
            val track=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND
                strokeWidth=dp(14).toFloat()
                color=tint(white,90)
            }
            val fill=Paint(track).apply{
                color=white
                setShadowLayer(dp(3).toFloat(),0f,dp(1).toFloat(),Color.argb(70,142,50,0))
            }
            val handle=Paint(fill).apply{strokeWidth=dp(4).toFloat()}
            init{setWillNotDraw(false)}
            override fun onDraw(canvas:Canvas){
                val radius=min(width*.42f,height*.78f)
                val x=width/2f
                val y=height*.89f
                val arc=RectF(x-radius,y-radius,x+radius,y+radius)
                canvas.drawArc(arc,180f,180f,false,track)
                val angle=180f*fraction
                canvas.drawArc(arc,180f,angle,false,fill)
                val a=Math.toRadians(angle.toDouble())
                canvas.drawCircle(x-radius*cos(a).toFloat(),y-radius*sin(a).toFloat(),dp(9).toFloat(),handle)
            }
        },0,-1)
        val center=panel()
        center.put(label("♨",21,white),h=22)
        val consumed=center.put(label("",30,white),h=39)
        val target=center.put(label("",13,white),h=23)
        gauge.addView(center,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM).apply{setMargins(dp(28),0,dp(28),0)})
        val metrics=mutableListOf<(DoubleArray)->Unit>()
        listOf(listOf(2,1),listOf(4,3)).forEach{pair->
            val row=put(panel(true),gap=12)
            pair.forEachIndexed{j,i->
                val box=row.put(card(p=10),0,gap=j*10)
                val line=box.put(panel(true))
                val values=line.put(panel(),0)
                values.put(label(names[i],15,center=false),h=24)
                val ratio=values.put(panel(true),h=23)
                val value=ratio.counterSlot(28,13,gray)
                val goalText=ratio.put(label("",13,gray,center=false),0,-1,3)
                line.put(label(symbols[i],21).apply{background=shape(tint(colors[i]),22)},38,38,3)
                val progress=box.put(panel(true),gap=3)
                val balance=progress.put(panel(true),60,20)
                val amount=balance.counterSlot(26,12,colors[i])
                val state=balance.put(label("",12,colors[i],center=false),0,-1,3)
                val meter=progress.put(Meter(this@MainActivity,colors[i]),0,7,5)
                metrics.add{v->
                    val used=v[i].roundToLong()
                    val goal=v[i+5].roundToLong()
                    value.display(fmt(used))
                    goalText.display("از "+fmt(goal)+" گرم")
                    amount.display(fmt(abs(goal-used)))
                    state.display(if(used>goal)"اضافه" else "مانده")
                    meter.fraction=v[i]/v[i+5]
                }
                box.feedback()
                box.setOnClickListener{metric=i;nutrition=true;trends=false;render()}
            }
        }
        animateNutrition(this,s,g){v->
            val used=v[0].roundToLong()
            val goal=v[5].roundToLong()
            val delta=goal-used
            left.display(fmt(abs(delta)))
            status.display(if(delta<0)"اضافه" else "باقی‌مانده")
            consumed.display(fmt(used))
            target.display("از "+fmt(goal)+" کالری")
            gauge.fraction=(v[0]/v[5]).coerceIn(0.0,1.0).toFloat()
            gauge.invalidate()
            metrics.forEach{it(v)}
        }
        val activity=put(panel(true),gap=12)
        val steps=activity.put(panel(c=Color.rgb(234,250,242),p=10),0)
        val selected=day
        val manual=prefs.getInt("steps$selected",-1)
        val heading=steps.put(label("قدم‌ها   👟",16),h=29)
        val stepStatus=steps.put(label("",14,colors[5]),h=30)
        val reading=steps.put(panel(true),h=30).apply{visibility=View.GONE}
        val stepValue=reading.counterSlot(40,14,colors[5])
        reading.put(label("از "+fmt(g[5].roundToLong()),14,colors[5],center=false),0,-1,3)
        val percentage=reading.put(label("",14,colors[5]),38,-1)
        val progress=steps.put(Meter(this@MainActivity,colors[5]),h=7,gap=6)
        fun showCount(auto:Long?,status:String){
            val saved=prefs.getLong("healthSteps$selected",-1)
            val n=auto?:saved.takeIf{it>=0}?:manual.toLong()
            heading.text=if(auto!=null)"قدم‌ها · خودکار" else if(saved>=0)"قدم‌ها · پشتیبان" else if(manual>=0)"قدم‌ها · دستی" else "قدم‌ها   👟"
            stepStatus.visibility=if(n<0)View.VISIBLE else View.GONE
            reading.visibility=if(n<0)View.GONE else View.VISIBLE
            if(n<0){
                stepsCount.clear()
                stepStatus.display(status)
                progress.fraction=0.0
            }else stepsCount.update(steps,doubleArrayOf(n.toDouble()),500){v->
                val count=v[0].roundToLong()
                stepValue.display(fmt(count))
                percentage.display(fmt((count*100.0/g[5]).roundToLong())+"٪")
                progress.fraction=count/g[5]
            }
        }
        steps.setOnClickListener{connectSteps(manual)}
        if(canReadSteps())lastSteps?.takeIf{it.first==selected}?.let{showCount(it.second,"")}
        updateSteps={
            val token=++stepsRequest
            readDaySteps(selected){count,status->
                if(token!=stepsRequest || isDestroyed)return@readDaySteps
                lastSteps=count?.let{selected to it}
                showCount(count,status?:"داده‌ای ثبت نشده")
                if(selected==trackingDay() && status==null)TodayWidget.stepsRead(this@MainActivity,selected,count)
            }
        }
        updateSteps()
        val workout=activity.put(panel(c=Color.rgb(235,245,255),p=10),0,gap=10)
        workout.put(label("تمرین   🏋️",16),h=31)
        val book=workouts()
        val moves=book.active(day)?.on(day)
        if(moves.isNullOrEmpty()){
            exerciseCount.clear()
            workout.put(label(if(moves==null)"بدون برنامه" else "روز استراحت",14,gray),h=41)
        }else{
            val summary=workout.put(panel(true),h=41).apply{gravity=Gravity.CENTER}
            val completed=summary.counterSlot(20,14,gray)
            summary.put(label("از "+fmt(moves.size)+" حرکت",14,gray,center=false),-2,-1,3)
            val done=book.logs.count{it.day==day}
            exerciseCount.update(workout,doubleArrayOf(done.toDouble()),500){v->
                completed.display(fmt(v[0].roundToInt()))
            }
        }
        steps.feedback()
        workout.feedback()
        workout.setOnClickListener{training=true;render()}
        val body=put(card(),gap=12)
        body.put(label("ترکیب بدن",19,center=false),h=32)
        val m=db.latest(day)
        if(m==null){
            bodyStats.clear()
            body.put(label("ورود فایل ترازو از تنظیمات  ‹",14,gray,center=false),h=48).setOnClickListener{settings()}
        }else{
            val weight=body.put(label("",14,gray,center=false),h=30)
            val stamp=date(m.day,"d MMMM yyyy")
            val percentages=mutableListOf<TextView>()
            val row=body.put(panel(true),gap=8)
            listOf("چربی بدن" to m.fat,"توده بدون چربی" to m.fat?.let{100-it}).forEachIndexed{i,(name,value)->
                val c=if(i==0)orange else colors[4]
                val cell=row.put(panel(c=tint(c),p=8),0,gap=i*8)
                cell.contentDescription=name+" "+(value?.let{fmt(it)+" درصد"}?:"ثبت نشده")
                cell.put(icon(if(i==0)"fat" else "meat",null,47),h=52)
                percentages.add(cell.put(label("—",23,c),h=36))
            }
            val readings=listOfNotNull(m.kg,m.fat).toDoubleArray()
            bodyStats.update(body,readings,380,readings){v->
                weight.display("وزن "+fmt(v[0])+" کیلوگرم  ·  "+stamp)
                if(v.size==2){
                    percentages[0].display(fmt(v[1])+"٪")
                    percentages[1].display(fmt(100-v[1])+"٪")
                }
            }
        }
    }
    fun LinearLayout.details(all:List<Entry>,today:List<Entry>,s:List<Double>){
        val g=goals
        val selectors=put(panel(true),gap=12)
        val metrics=mutableListOf<(DoubleArray)->Unit>()
        val changedMetric=lastMetric!=metric
        for(i in 0..4){
            val col=selectors.put(card(p=9),0,gap=if(i==0)0 else 5)
            if(metric==i)col.background=shape(Color.rgb(250,252,255),16).apply{setStroke(dp(1),this@MainActivity.colors[i]);setColor(lightShade(this@MainActivity.colors[i]))}
            col.put(label(symbols[i],21),h=30)
            col.put(label(names[i],12),h=22)
            val amount=col.put(label("",17),h=27)
            val goal=col.put(label("",12,gray),h=22)
            val meter=col.put(Meter(this@MainActivity,colors[i]),h=6,gap=5)
            metrics.add{v->
                amount.display(fmt(v[i].roundToLong()))
                goal.display("از "+fmt(v[i+5].roundToLong()))
                meter.fraction=v[i]/v[i+5]
            }
            col.feedback()
            if(i==metric && changedMetric)col.enter(y=dp(5).toFloat(),millis=180)
            col.setOnClickListener{if(metric!=i){metric=i;render()}}
        }
        val i=metric
        val c=colors[i]
        val unit=if(i==0)" کالری" else " گرم"
        val chart=put(card(p=10),gap=14)
        val heading=chart.put(panel(true))
        heading.put(label(names[i]+" هفتگی",17,center=false),0,34)
        val goalLabel=heading.put(label("",13,c).apply{background=shape(tint(c))},0,32)
        val values=days.map{d->all.filter{it.reportDay==d}.takeIf{it.isNotEmpty()}?.sumOf{it.totals[i]}}
        val plot=chart.put(FrameLayout(this@MainActivity),h=164,gap=8)
        val columns=panel(true)
        val labels=mutableListOf<TextView>()
        val full=dp(108).toFloat()
        val heights=FloatArray(7)
        val selectedIndex=days.indexOf(day)
        val bars=object:View(this@MainActivity){
            val density=resources.displayMetrics.density
            val active=ChartBar(c,density)
            val muted=ChartBar(c,density,muted=true)
            val empty=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=light}
            val goal=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                color=c;strokeWidth=density
                pathEffect=DashPathEffect(floatArrayOf(5*density,4*density),0f)
            }
            var goalHeight=0f
            override fun onDraw(canvas:Canvas){
                val base=height-dp(26).toFloat()
                canvas.drawLine(0f,base-goalHeight,width.toFloat(),base-goalHeight,goal)
                for(j in heights.indices){
                    val column=columns.getChildAt(j)
                    val x=(column.left+column.right)/2f
                    val w=minOf(dp(28).toFloat(),column.width*.8f)
                    val top=base-heights[j]
                    if(values[j]==null && heights[j]<=dp(2)){
                        canvas.drawRoundRect(x-w/2,top,x+w/2,base,density,density,empty)
                    }else{
                        val style=if(j==selectedIndex)active else muted
                        style.draw(canvas,x,w,top,base)
                    }
                }
            }
        }
        plot.addView(bars,FrameLayout.LayoutParams(-1,-1))
        plot.addView(columns,FrameLayout.LayoutParams(-1,-1))
        days.forEachIndexed{j,d->
            val column=columns.put(panel(),0,-1)
            column.gravity=Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            labels.add(column.put(label("",12,if(day==d)c else gray).apply{
                // Leave a gap in the goal line behind a value as it moves past the target.
                background=android.graphics.drawable.InsetDrawable(shape(white,4),dp(2),dp(3),dp(2),dp(3))
            },h=24))
            column.put(Space(this@MainActivity),h=108)
            column.put(label(date(d,"EEEE"),11,if(day==d)c else ink),h=26)
            column.setOnClickListener{choose(d)}
        }
        if(changedMetric || lastDay !in days)weekly.clear()
        val weekValues=DoubleArray(8){j->if(j==7)g[i] else values[j]?:0.0}
        weekly.update(plot,weekValues,500,DoubleArray(8).apply{this[7]=g[i]}){v->
            val top=v.maxOrNull()!!
            for(j in heights.indices){
                val h=max(dp(2).toFloat(),full*(v[j]/top).toFloat())
                heights[j]=h
                labels[j].translationY=full-h
                labels[j].display(if(values[j]==null && v[j]==0.0)"—" else fmt(v[j].roundToLong()))
            }
            bars.goalHeight=full*(v[7]/top).toFloat()
            bars.invalidate()
        }
        val summary=put(panel(true,tint(c),8),gap=12)
        val left=summary.put(panel(),0)
        val remaining=left.put(label("",17,c),h=30)
        val status=left.put(label("",13,gray),h=23)
        val used=summary.put(panel(),0)
        val total=used.put(label("",17,c),h=30)
        used.put(label("مصرف روز",13,gray),h=23)
        if(changedMetric)summary.enter(y=dp(6).toFloat())
        animateNutrition(this,s,g){v->
            metrics.forEach{it(v)}
            val consumed=v[i].roundToLong()
            val goal=v[i+5].roundToLong()
            val delta=goal-consumed
            remaining.display(fmt(abs(delta))+unit)
            status.display(if(delta<0)"بیشتر از هدف" else "باقی‌مانده تا هدف")
            total.display(fmt(consumed)+unit)
            goalLabel.display("هدف "+fmt(goal)+unit)
        }
        calendar()
        val list=put(card(),gap=5)
        list.put(label("غذاهای روز   ·   "+fmt(today.size)+" مورد",17,center=false),h=32)
        if(today.isEmpty())list.put(label("برای ثبت اولین غذا، روی دکمه موز بزنید",14,gray,false),h=58).setOnClickListener{search()}
        val previous=mealRows
        mealRows=today.associateBy{it.id}
        if(lastDay!=day)list.enter(y=dp(8).toFloat())
        val sameList=lastDay==day && lastMetric>=0
        val oldPositions=if(sameList)previous.keys.reversed().withIndex().associate{it.value to it.index} else emptyMap()
        val shifts=mutableListOf<Pair<View,Int>>()
        today.asReversed().forEachIndexed{index,e->
            list.put(View(this@MainActivity).apply{setBackgroundColor(light)},h=1)
            val row=list.put(panel(true),h=55)
            row.put(label(e.time.map{if(it.isDigit())'۰'+it.digitToInt() else it}.joinToString(""),12,gray),43)
            row.put(label(e.food.name,14),0)
            row.put(label(fmt(e.qty)+" "+e.unit,12,gray),0)
            val amount=row.put(label(fmt(e.totals[i])+unit,13,c).apply{background=shape(tint(c))},0,32)
            val old=previous[e.id]
            val shift=(oldPositions[e.id]?:index)-index
            if(shift!=0)shifts.add(row to dp(56)*shift.coerceIn(-1,1))
            if(sameList && old!=e){
                row.enter(x=dp(14).toFloat())
                Counters().update(amount,doubleArrayOf(e.totals[i]),360,doubleArrayOf(old?.totals?.get(i)?:0.0)){
                    amount.display(fmt(it[0])+unit)
                }
            }
            row.put(icon("trash",null,24).apply{
                contentDescription="برای حذف "+e.food.name+" نگه دارید"
                setOnClickListener{message("برای حذف، سطل را نگه دارید")}
                setOnLongClickListener{
                    if(db.writableDatabase.delete("meals","id=?",arrayOf(e.id.toString()))==1){
                        dataChanged()
                        message(e.food.name+" حذف شد")
                    }
                    true
                }
            },48,48)
            row.setOnClickListener{edit(e)}
        }
        if(shifts.isNotEmpty())Motion().play(list,240){t->
            shifts.forEach{(row,dy)->row.translationY=dy*(1-t)}
        }
        lastMetric=metric
    }
    fun lightShade(c:Int)=Color.rgb(232+Color.red(c)/12,232+Color.green(c)/12,232+Color.blue(c)/12)
    fun message(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    fun sheet(title:String,fullScreen:Boolean=false,headerActions:LinearLayout.(Dialog)->Unit={},content:LinearLayout.(Dialog)->Unit){
        val dialog=if(fullScreen)Dialog(this,android.R.style.Theme_Material_Light_NoActionBar) else Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box=panel(p=18)
        val head=box.put(panel(true))
        head.put(label(title,21,center=false),0,48)
        head.headerActions(dialog)
        head.put(label("×",24,gray),48,48).setOnClickListener{dialog.dismiss()}
        box.content(dialog)
        if(fullScreen){
            dialog.window?.setDecorFitsSystemWindows(false)
            box.clipChildren=true
            box.clipToPadding=true
            box.setOnApplyWindowInsetsListener{v,insets->
                val safe=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(dp(16)+safe.left,dp(6)+safe.top,dp(16)+safe.right,safe.bottom)
                insets
            }
            dialog.setContentView(box)
        }else dialog.setContentView(ScrollView(this).apply{addView(box)})
        dialog.window!!.apply{
            setBackgroundDrawable(shape(white,if(fullScreen)0 else 24))
            setGravity(Gravity.BOTTOM)
            setWindowAnimations(if(android.animation.ValueAnimator.areAnimatorsEnabled())
                resources.getIdentifier("SheetMotion","style",packageName) else 0)
            setLayout(-1,if(fullScreen)-1 else -2)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
    }
    fun LinearLayout.field(hintText:String,value:String="",numeric:Boolean=true)=put(EditText(this@MainActivity).apply{
        typeface=font;textSize=16f;hint=hintText;setText(value);setTextColor(ink);setHintTextColor(gray)
        setSingleLine()
        if(numeric){
            setRawInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        }
        background=shape(light,13)
        setPadding(dp(12),0,dp(12),0)
    },h=52,gap=7)
    fun EditText.watch(fn:()->Unit){
        addTextChangedListener(object:TextWatcher{
            override fun afterTextChanged(s:Editable?)=fn()
            override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
            override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
        })
    }
    fun EditText.value()=number(text.toString())
    fun stepDialog(count:Int)=sheet("قدم‌های "+date(day,"d MMMM")){dialog->
        val input=field("تعداد قدم",if(count<0)"" else count.toString())
        put(action("ذخیره"){
            val n=input.value()
            if(n==null || n%1!=0.0)message("تعداد قدم را صحیح وارد کنید")
            else{prefs.edit().putInt("steps$day",n.toInt()).apply();dialog.dismiss();dataChanged()}
        },h=52,gap=12)
    }
    private fun snapshot(includeCatalog:Boolean=true):Snapshot{
        val raw=db.readableDatabase.rawQuery("SELECT raw FROM measurements ORDER BY day,stamp",null).use{c->
            buildList{while(c.moveToNext())add(c.getString(0))}
        }
        return Snapshot(db.entries(listOf(LocalDate.of(1,1,1),LocalDate.of(9999,12,31))),raw,goals,
            prefs.all.filterKeys{it.startsWith("steps")}.mapValues{it.value as Int},
            if(includeCatalog)prefs.getStringSet("custom",emptySet()).orEmpty().toSet() else emptySet(),
            if(includeCatalog && catalogFile.baseFile.exists())catalogFile.readFully().decodeToString() else "",
            prefs.all.filterKeys{it.startsWith("healthSteps")}.mapKeys{it.key.removePrefix("healthSteps")}.mapValues{it.value as Long},workouts())
    }
    private fun restoreSettings(data:Snapshot){
        if(data.catalog.isEmpty())catalogFile.delete() else {
            val stream=catalogFile.startWrite()
            try{stream.write(data.catalog.toByteArray());catalogFile.finishWrite(stream)}
            catch(e:Exception){catalogFile.failWrite(stream);throw e}
        }
        val editor=prefs.edit().clear().putStringSet("custom",data.custom).putString("workouts",data.workouts.json().toString())
        data.goals.forEachIndexed{i,v->editor.putFloat("g$i",v.toFloat())}
        data.healthSteps.forEach{(k,v)->editor.putLong("healthSteps$k",v)}
        data.steps.forEach{(k,v)->editor.putInt(k,v)}
        check(editor.commit())
    }
    private fun restore(data:Snapshot){
        val old=snapshot()
        val sql=db.writableDatabase
        sql.beginTransaction()
        try{
            sql.delete("meals",null,null)
            sql.delete("measurements",null,null)
            data.meals.forEach{db.save(it)}
            data.measurements.forEach{line->
                sql.execSQL("INSERT INTO measurements VALUES(?,?,?)",arrayOf(line.substringBefore(','),scale(line).day.toString(),line))
            }
            restoreSettings(data)
            sql.setTransactionSuccessful()
        }catch(e:Exception){restoreSettings(old);throw e}
        finally{sql.endTransaction()}
    }
    private val historyPermission="android.permission.health.READ_HEALTH_DATA_HISTORY"
    private var pendingExport:(()->Unit)?=null
    private fun exportFile(uri:android.net.Uri,full:Boolean){
        val missing=listOf(readSteps,historyPermission).filter{
            checkSelfPermission(it)!=0 && runCatching{packageManager.getPermissionInfo(it,0)}.isSuccess
        }
        fun start(){
            collectSteps{live,partial->
                Thread{
                    val result=runCatching{
                        val data=snapshot(full)
                        val text=if(full)data.copy(healthSteps=data.healthSteps+live).encode() else data.analysisJson(live)
                        requireNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{it.write(text)}
                    }
                    runOnUiThread{message(when{
                        result.isFailure->"ذخیره فایل انجام نشد"
                        partial->"فایل ذخیره شد. دسترسی به تاریخچهٔ قدم‌ها کامل نبود."
                        else->"فایل ذخیره شد"
                    })}
                }.start()
            }
        }
        if(missing.isEmpty())start() else {
            pendingExport=::start
            try{requestPermissions(missing.toTypedArray(),92)}
            catch(_:RuntimeException){pendingExport=null;start()}
        }
    }
    private fun collectSteps(done:(Map<String,Long>,Boolean)->Unit){
        val manager=getSystemService(HealthConnectManager::class.java)
        if(manager==null || !canReadSteps()){done(emptyMap(),true);return}
        val today=trackingDay()
        val counts=mutableMapOf<String,Long>()
        val type=StepsRecord.STEPS_COUNT_TOTAL
        fun fetch(from:LocalDate,partial:Boolean){
            val end=minOf(from.plusDays(90),today.plusDays(1))
            if(from>=end){done(counts,partial);return}
            val range=LocalTimeRangeFilter.Builder().setStartTime(from.atTime(dayStart))
                .setEndTime(end.atTime(dayStart)).build()
            val request=AggregateRecordsRequest.Builder<Long>(range).addAggregationType(type).build()
            try{
                manager.aggregateGroupByPeriod(request,Period.ofDays(1),mainExecutor,
                    object:OutcomeReceiver<List<AggregateRecordsGroupedByPeriodResponse<Long>>,HealthConnectException>{
                        override fun onResult(result:List<AggregateRecordsGroupedByPeriodResponse<Long>>){
                            result.forEach{row->row.get(type)?.let{counts[row.startTime.toLocalDate().toString()]=it}}
                            fetch(end,partial)
                        }
                        override fun onError(error:HealthConnectException){fetch(end,true)}
                    })
            }catch(_:RuntimeException){done(counts,true)}
        }
        fun recent()=fetch(today.minusDays(29),true)
        try{
            val range=TimeInstantRangeFilter.Builder().setStartTime(Instant.EPOCH).setEndTime(Instant.now()).build()
            val first=ReadRecordsRequestUsingFilters.Builder(StepsRecord::class.java)
                .setTimeRangeFilter(range).setAscending(true).setPageSize(1).build()
            manager.readRecords(first,mainExecutor,object:OutcomeReceiver<ReadRecordsResponse<StepsRecord>,HealthConnectException>{
                override fun onResult(result:ReadRecordsResponse<StepsRecord>){
                    val start=result.records.firstOrNull()?.startTime
                    if(start==null){recent();return}
                    fetch(start.atZone(ZoneId.systemDefault()).toLocalDate().minusDays(1),checkSelfPermission(historyPermission)!=0)
                }
                override fun onError(error:HealthConnectException){recent()}
            })
        }catch(_:RuntimeException){recent()}
    }
    private fun workoutSummary(book:Workouts):String {
        val days=book.logs.map{it.day}.toSet().size
        return fmt(book.plans.size)+" برنامهٔ تمرینی، "+fmt(days)+" روز تمرین، "+fmt(book.logs.size)+" حرکت ثبت‌شده"
    }
    private fun backupFile(uri:android.net.Uri){
        Thread{
            runCatching{
                run{
                    val data=Snapshot.decode(requireNotNull(contentResolver.openInputStream(uri)).bufferedReader().use{it.readText()})
                    val items=if(data.catalog.isBlank())emptyList() else parseCatalog(data.catalog)
                    runOnUiThread{
                        if(!isDestroyed && !isFinishing) AlertDialog.Builder(this).setTitle("بازیابی پشتیبان")
                            .setMessage(fmt(data.meals.size)+" وعده، "+fmt(data.measurements.size)+" اندازه‌گیری و "+fmt(items.size+data.custom.size)+" غذای شخصی یا واردشده\n"+workoutSummary(data.workouts)+"\nبا تأیید شما همه اطلاعات محلی و هدف‌ها جایگزین می‌شوند.")
                            .setNegativeButton("انصراف",null).setPositiveButton("جایگزینی"){_,_->
                                val busy=AlertDialog.Builder(this).setMessage("در حال بازیابی…").setCancelable(false).show()
                                Thread{
                                    val result=runCatching{restore(data)}
                                    runOnUiThread{
                                        if(!isDestroyed){
                                            busy.dismiss()
                                            result.onSuccess{imported=items;lastSteps=null;dataChanged();message("بازیابی کامل شد")}
                                                .onFailure{message("بازیابی انجام نشد")}
                                        }
                                    }
                                }.start()
                            }.show()
                    }
                }
            }.onFailure{runOnUiThread{message("فایل پشتیبان معتبر نیست یا خوانده نشد")}}
        }.start()
    }
    fun settings()=sheet("تنظیمات"){dialog->
        put(label("پشتیبان و انتقال به گوشی جدید",17,center=false),h=38)
        put(label(workoutSummary(workouts()),14,gray,center=false),h=30)
        put(label("خروجی کامل شامل برنامه‌ها، وزنه و تکرار هر حرکت است.",13,gray,center=false),h=30)
        val backup=put(panel(true))
        backup.put(action("خروجی کامل"){
            dialog.dismiss()
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
                type="application/json";addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_TITLE,"HealthyPack-"+trackingDay()+".json")
            },21)
        },0,48)
        backup.put(label("بازیابی از فایل",15,colors[1]).apply{background=shape(light)},0,48,8).setOnClickListener{
            dialog.dismiss()
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},22)
        }
        put(label("خروجی داده برای تحلیل با ChatGPT",16,colors[1]).apply{
            background=shape(tint(colors[1]))
        },h=50,gap=12).setOnClickListener{
            dialog.dismiss()
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
                type="application/json";addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_TITLE,"HealthyPack-analysis-"+trackingDay()+".json")
            },23)
        }
        put(label("وعده‌ها، ترازو، هدف‌ها و قدم‌ها بدون بانک غذا",13,gray),h=26)
        put(label("هر دو خروجی شامل تمام سوابق مجاز قدم‌ها هستند.",12,gray),h=24)
        put(label("برای بازیابی، فایل خروجی کامل را نگه دارید.",12,gray),h=24)
        put(label("ورود بانک غذا از فایل JSON",15,colors[1]),h=52).setOnClickListener{
            dialog.dismiss()
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},12)
        }
        val fields=goals.mapIndexed{i,v->
            put(label(names[i]+if(i in 1..4)" (گرم)" else "",14,center=false),h=25,gap=6)
            field(names[i],v.toString().removeSuffix(".0"))
        }
        put(action("ذخیره هدف‌ها"){
            val values=fields.map{it.value()?:0.0}
            if(values.any{it<0.1})message("هدف‌ها باید مثبت باشند")
            else{
                val editor=prefs.edit()
                values.forEachIndexed{i,v->editor.putFloat("g$i",v.toFloat())}
                editor.apply();dialog.dismiss();dataChanged()
            }
        },h=52,gap=16)
        put(label("ورود فایل CSV ترازو",15,orange),h=52).setOnClickListener{
            dialog.dismiss()
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},11)
        }
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        val uri=data?.data?:return
        if(resultCode!=RESULT_OK)return
        if(requestCode==23 || requestCode==21){exportFile(uri,requestCode==21);return}
        if(requestCode==22){backupFile(uri);return}
        if(requestCode==12){
            Thread {
                val result=runCatching{
                    val bytes=requireNotNull(contentResolver.openInputStream(uri)).use{it.readNBytes(8_000_001)}
                    require(bytes.size<=8_000_000)
                    val parsed=parseCatalog(bytes.decodeToString())
                    val out=catalogFile.startWrite()
                    try{out.write(bytes);catalogFile.finishWrite(out)}
                    catch(e:Exception){catalogFile.failWrite(out);throw e}
                    parsed
                }
                runOnUiThread{
                    result.onSuccess{imported=it;message(fmt(it.size)+" غذا به بانک وارد شد")}
                        .onFailure{message("فایل معتبر نیست. قالب و مقادیر غذایی JSON را بررسی کنید.")}
                }
            }.start()
            return
        }
        if(requestCode==11)importScaleFile(uri)
    }
    private fun importScaleFile(uri:Uri,shared:Boolean=false){
        Thread{
            val result=runCatching{
                val stream=contentResolver.openInputStream(uri)?:throw java.io.IOException()
                // Read an external sender's stream before taking the diary's write lock.
                val input=if(shared)stream.use{readSharedScale(it)} else stream
                input.bufferedReader().useLines{db.importScale(it)}
            }
            runOnUiThread{
                if(!isDestroyed && !isFinishing){
                    result.onSuccess{message(fmt(it)+" اندازه‌گیری خوانده شد");render()}
                        .onFailure{
                            message(when(it){
                                is SharedScaleTooLarge -> "فایل‌های بزرگ‌تر از ۸ مگابایت را از تنظیمات وارد کنید."
                                is SecurityException, is java.io.IOException -> "فایل در دسترس نیست. آن را از تنظیمات وارد کنید."
                                else -> "فایل ترازو خوانده نشد. قالب تاریخ، وزن و درصد چربی را بررسی کنید."
                            })
                        }
                }
            }
        }.start()
    }
    fun customFoods()=prefs.getStringSet("custom",emptySet()).orEmpty().map{line->
        readCustomFood(line)
    }
    private fun validPortion(n:Double,bulk:Boolean)=if(bulk)n in 1.0..400.0 else n in 0.1..10.0

    private fun LinearLayout.portionControls(qty:EditText,plus:View,minus:View,bulk:()->Boolean):()->Boolean{
        val slider=put(SeekBar(this@MainActivity),h=48)
        slider.layoutDirection=View.LAYOUT_DIRECTION_LTR
        slider.progressTintList=android.content.res.ColorStateList.valueOf(orange)
        slider.thumbTintList=slider.progressTintList
        fun upper()=if(bulk())400.0 else 10.0
        fun lower()=if(bulk())1.0 else 0.1
        fun setAmount(n:Double){
            val value=n.coerceIn(lower(),upper())
            qty.setText(java.math.BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString())
            qty.setSelection(qty.length())
        }
        plus.feedback();minus.feedback()
        plus.setOnClickListener{setAmount((qty.value()?:0.0)+1)}
        minus.setOnClickListener{setAmount((qty.value()?:lower())-1)}
        var dragging=false
        slider.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(view:SeekBar,n:Int,user:Boolean){
                if(user)setAmount(if(bulk())n.toDouble() else n/10.0)
            }
            override fun onStartTrackingTouch(view:SeekBar){dragging=true}
            override fun onStopTrackingTouch(view:SeekBar){dragging=false}
        })
        return {
            slider.min=1
            slider.max=if(bulk())400 else 100
            slider.progress=((qty.value()?:lower()).coerceIn(lower(),upper())*(if(bulk())1 else 10)).roundToInt()
            dragging
        }
    }

    private fun mealText(afterSave:()->Unit)=sheet("ثبت از متن JSON"){dialog->
        put(label("مقادیر هر ردیف برای کل غذای خورده‌شده است.",14,gray),h=34)
        put(label("کپی دستور و نمونه برای ChatGPT",15,colors[1]),h=48).setOnClickListener{
            getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("HealthyPack",mealPrompt))
            message("دستور و نمونه کپی شد")
        }
        val input=put(EditText(this@MainActivity).apply{
            hint="متن JSON را اینجا بچسبانید"
            textDirection=View.TEXT_DIRECTION_LTR
            gravity=Gravity.TOP or Gravity.LEFT
            background=shape(light,12)
            setPadding(dp(10),dp(10),dp(10),dp(10))
            textSize=14f
            setHorizontallyScrolling(false)
            setOnTouchListener{v,e->
                if(v.canScrollVertically(1)||v.canScrollVertically(-1))
                    v.parent.requestDisallowInterceptTouchEvent(e.actionMasked==MotionEvent.ACTION_MOVE || e.actionMasked==MotionEvent.ACTION_DOWN)
                false
            }
        },h=146)
        val preview=put(panel(),gap=10)
        val previewTotals=Counters()
        fun refresh(){
            preview.removeAllViews()
            if(input.text.isBlank())return
            val meals=runCatching{parseMealText(input.text.toString())}.getOrNull()
            if(meals==null){
                preview.put(label("نام، مقدار، واحد و پنج شاخص غذایی را بررسی کنید.",14,Color.RED),h=42)
                return
            }
            preview.put(label(date(day),14,gray),h=32)
            val additions=newFoods(meals,imported+(customFoods()+foods).map{CatalogItem(emptyList(),listOf(it))})
            if(additions.isNotEmpty())preview.put(label(fmt(additions.size)+" غذای جدید به فهرست اضافه می‌شود",13,colors[4]),h=30)
            meals.forEach{meal->
                val row=preview.put(panel(true))
                row.put(label(meal.food.name,15,center=false),0,40)
                row.put(label(fmt(meal.quantity)+" "+meal.food.unit,13,gray),85,40)
                row.put(label(fmt(meal.totals[0])+" کالری",14,orange),100,40)
            }
            val totals=preview.put(panel(c=light,p=10),gap=6)
            val amounts=List(5){i->
                val row=totals.put(panel(true))
                row.put(label(names[i],14,center=false),0,30)
                row.put(label("",15,colors[i]),0,30)
            }
            previewTotals.update(totals,DoubleArray(5){i->meals.sumOf{it.totals[i]}},300){v->
                amounts.forEachIndexed{i,label->label.display(fmt(v[i])+if(i==0)" کالری" else " گرم")}
            }
            preview.put(action("ثبت "+fmt(meals.size)+" غذا"){
                val time=LocalTime.now().toString().take(5)
                runCatching{
                    db.saveAll(meals.map{Entry(0,calendarDay(day,time),time,it.food,it.quantity,false)})
                    if(additions.isNotEmpty()){
                        val existing=prefs.getStringSet("custom",emptySet()).orEmpty()
                        prefs.edit().putStringSet("custom",existing+additions.map{it.customRecord()}).apply()
                    }
                }
                    .onSuccess{dialog.dismiss();afterSave();message("غذاها ثبت شدند")}
                    .onFailure{message("ثبت انجام نشد")}
            },h=50,gap=10)
        }
        input.watch{refresh()}
    }

    private var refreshFoodList:(()->Unit)?=null
    fun search(){
        if(refreshFoodList!=null)return
        val pending=linkedMapOf<CatalogItem,Entry>()
        var reloadList:()->Unit={}
        sheet("ثبت غذا",fullScreen=true,headerActions={dialog->
            put(label("json",16,colors[1]),56,48).setOnClickListener{
                mealText{
                    if(pending.isEmpty())dialog.dismiss() else reloadList()
                    dataChanged()
                }
            }
            put(label("+",26,orange).apply{contentDescription="غذای جدید"},48,48)
                .setOnClickListener{custom()}
        }){dialog->
        val searchBox=put(panel(true,c=light,r=13),h=52,gap=7)
        val query=searchBox.field("جست‌وجوی غذا",numeric=false).apply{
            layoutParams=LinearLayout.LayoutParams(0,-1,1f)
            background=null
        }
        val clear=searchBox.put(label("×",24,gray).apply{
            contentDescription="پاک کردن متن جست‌وجو"
            visibility=View.INVISIBLE
            setOnClickListener{query.text.clear()}
        },48,48)
        val viewport=ScrollView(this@MainActivity).apply{
            clipChildren=true
            clipToPadding=true
            isFocusableInTouchMode=true
        }
        addView(viewport,LinearLayout.LayoutParams(-1,0,1f).apply{topMargin=dp(8)})
        val list=panel()
        viewport.addView(list)
        val save=put(action("ثبت گروهی"){ },h=50,gap=8)
        val batch=Counters()
        fun summary(dragging:Boolean=false){
            save.isEnabled=pending.isNotEmpty() && pending.values.all{it.qty>0}
            save.alpha=if(save.isEnabled)1f else 0.55f
            if(pending.isEmpty()){
                batch.clear()
                save.display("برای انتخاب غذا روی ＋ بزنید")
            }else{
                val prefix="ثبت "+fmt(pending.size)+" غذا   ·   "
                batch.update(save,doubleArrayOf(pending.values.sumOf{it.totals[0]}),if(dragging)0 else 180){
                    save.display(prefix+fmt(it[0])+" کالری")
                }
            }
        }
        save.setOnClickListener{
            val time=LocalTime.now().toString().take(5)
            runCatching{db.saveAll(pending.values.map{it.copy(day=calendarDay(day,time),time=time)})}
                .onSuccess{dialog.dismiss();dataChanged();message(fmt(pending.size)+" غذا ثبت شد")}
                .onFailure{message("ثبت انجام نشد. دوباره تلاش کنید")}
        }
        summary()
        fun key(s:String)=s.replace('ي','ی').replace('ك','ک').replace(" ","").replace("‌","")
        var indexedImported:List<CatalogItem>?=null
        var indexedCustom:Set<String>?=null
        var searchIndex=emptyList<Pair<CatalogItem,List<String>>>()
        fun catalogIndex():List<Pair<CatalogItem,List<String>>>{
            val custom=prefs.getStringSet("custom",emptySet()).orEmpty()
            if(indexedImported!==imported || indexedCustom!=custom){
                indexedImported=imported
                indexedCustom=custom.toSet()
                val catalog=imported+(customFoods()+foods).map{CatalogItem(emptyList(),listOf(it))}
                searchIndex=catalog.map{item->item to (item.aliases+item.options.first().name).map(::key)}
            }
            return searchIndex
        }
        fun refresh(){
            viewport.scrollTo(0,0)
            list.removeAllViews()
            val term=key(query.text.toString())
            val matches=catalogIndex().mapNotNull{(item,keys)->
                if(term.isEmpty() || keys.any{it.contains(term)})item else null
            }
            fun page(start:Int){
            matches.subList(start,minOf(start+30,matches.size)).forEach{item->
                val food=item.options.first()
                val box=list.put(panel(),gap=4)
                val row=box.put(panel(true),h=50)
                row.put(label(food.name,15,center=false),0)
                val amount=row.put(label("",13,gray),0)
                val toggle=row.put(label("",22,orange),48,48)
                val choices=item.options.map{it to false}+
                    (if(food.baseUnit!=food.unit)listOf(food to true) else emptyList())
                fun initial(f:Food,serving:Boolean)=Entry(0,day,"00:00",f,
                    if(!serving && (f.baseUnit=="گرم" || f.baseUnit.startsWith("میلی")))100.0 else 1.0,serving)
                var editor:LinearLayout?=null
                var updateEditor:(Entry)->Unit={}
                fun bulk()=pending[item]?.unit?.let{it=="گرم" || it.startsWith("میلی")}==true
                val calories=Counters()
                fun drawAmount(dragging:Boolean=false){
                    val e=pending[item]
                    toggle.display(if(e==null)"＋" else "×")
                    if(e==null || e.qty<=0){
                        calories.clear()
                        val sample=initial(food,false)
                        amount.display(if(e==null)fmt(sample.qty)+" "+sample.unit else "مقدار نامعتبر")
                    }else calories.update(amount,doubleArrayOf(e.totals[0]),if(dragging)0 else 180){
                        amount.display(fmt(it[0])+" کالری")
                    }
                }
                fun draw(){
                    drawAmount()
                    val e=pending[item]
                    if(e==null){
                        editor?.visibility=View.GONE
                        summary()
                        return
                    }
                    if(editor==null){
                        val controls=box.put(panel(c=light,p=4))
                        editor=controls
                        val tools=controls.put(panel(true))
                        val plus=tools.put(label("+",22,orange),42,48)
                        val input=tools.field("مقدار")
                        input.layoutParams=LinearLayout.LayoutParams(0,dp(48),1f)
                        input.gravity=Gravity.CENTER
                        val minus=tools.put(label("−",22,orange),42,48)
                        val unit=tools.put(label("",13,colors[1]),0,48)
                        val syncSlider=controls.portionControls(input,plus,minus,::bulk)
                        updateEditor={entry->
                            unit.text=entry.unit+if(choices.size>1)" ▾" else ""
                            input.setText(entry.qty.toString().removeSuffix(".0"))
                            syncSlider()
                        }
                        unit.setOnClickListener{
                            val selected=pending[item]?:return@setOnClickListener
                            if(choices.size>1){
                                val next=choices[(choices.indexOf(selected.food to selected.serving)+1)%choices.size]
                                pending[item]=initial(next.first,next.second)
                                draw()
                            }
                        }
                        input.watch{
                            val selected=pending[item]?:return@watch
                            val n=input.value()?:0.0
                            val dragging=syncSlider()
                            pending[item]=selected.copy(qty=if(validPortion(n,bulk()))n else 0.0)
                            drawAmount(dragging)
                            summary(dragging)
                        }
                    }
                    editor?.visibility=View.VISIBLE
                    updateEditor(e)
                    summary()
                }
                toggle.feedback()
                toggle.setOnClickListener{
                    if(android.animation.ValueAnimator.areAnimatorsEnabled()){
                        val bounds=android.transition.ChangeBounds().apply{duration=180}
                        for(j in 0 until list.childCount)bounds.addTarget(list.getChildAt(j))
                        android.transition.TransitionManager.beginDelayedTransition(list,bounds)
                    }
                    if(pending.remove(item)==null)pending[item]=initial(food,false)
                    draw()
                    if(item in pending)editor?.enter(y=-dp(6).toFloat(),millis=190)
                }
                row.setOnClickListener{
                    if(pending.isNotEmpty()){toggle.performClick();return@setOnClickListener}
                    dialog.dismiss()
                    fun select(f:Food){
                        val time=LocalTime.now().toString().take(5)
                        edit(initial(f,false).copy(day=calendarDay(day,time),time=time))
                    }
                    if(item.options.size==1)select(food)
                    else sheet("واحد مصرف"){picker->
                        item.options.forEach{f->put(label(f.unit,16,colors[1]),h=52).setOnClickListener{picker.dismiss();select(f)}}
                    }
                }
                if(pending.containsKey(item))draw() else drawAmount()
            }
            if(start+30<matches.size)list.put(label("نمایش بیشتر",15,orange),h=52).setOnClickListener{list.removeView(it);page(start+30)}
            }
            page(0)
            if(list.childCount==0)list.put(label("غذایی پیدا نشد",14,gray),h=48)
        }
        val searchHandler=android.os.Handler(android.os.Looper.getMainLooper())
        val refreshTask=Runnable{if(dialog.isShowing)refresh()}
        reloadList={
            searchHandler.removeCallbacks(refreshTask)
            refresh()
        }
        query.watch{
            clear.visibility=if(query.text.isEmpty())View.INVISIBLE else View.VISIBLE
            searchHandler.removeCallbacks(refreshTask)
            searchHandler.postDelayed(refreshTask,120)
        }
        refreshFoodList=reloadList
        dialog.setOnDismissListener{
            refreshFoodList=null
            searchHandler.removeCallbacks(refreshTask)
        }
        refresh()
        }
    }
    fun custom()=sheet("غذای جدید"){dialog->
        val name=field("نام غذا",numeric=false)
        put(label("ارزش غذایی در ۱۰۰ گرم",15,center=false),h=40)
        val fields=names.take(5).map{field(it)}
        put(action("ذخیره و تعیین مقدار"){
            val title=name.text.toString().trim()
            val values=fields.mapNotNull{it.value()}
            if(title.isBlank() || '|' in title || values.size!=5 || values.drop(1).any{it>100})
                message("نام و هر پنج مقدار را بررسی کنید")
            else{
                val catalog=prefs.getStringSet("custom",emptySet()).orEmpty().toMutableSet()
                catalog.removeAll{it.substringBefore('|')==title}
                catalog.add(title+"|"+values.joinToString(","))
                prefs.edit().putStringSet("custom",catalog).apply()
                dialog.dismiss()
                val time=LocalTime.now().toString().take(5)
                edit(Entry(0,calendarDay(day,time),time,Food(title,values),100.0,false))
            }
        },h=52,gap=14)
    }
    fun edit(e:Entry)=sheet(e.food.name){dialog->
        var record=e
        val reportLabel=put(label("روز گزارش: "+date(record.reportDay,"d MMMM")+"  ·  شروع ساعت ۳ صبح",13,gray),h=30)
        fun updateReport(){reportLabel.text="روز گزارش: "+date(record.reportDay,"d MMMM")+"  ·  شروع ساعت ۳ صبح"}
        val whenRow=put(panel(true))
        val dateLabel=whenRow.put(label(date(e.day),14),0,48)
        fun shift(n:Long){
            record=record.copy(day=record.day.plusDays(n))
            dateLabel.text=date(record.day)
            dateLabel.enter(x=-n*dp(12).toFloat(),millis=180)
            updateReport()
        }
        whenRow.put(label("روز قبل",12,orange),55,48).setOnClickListener{shift(-1)}
        whenRow.put(label("روز بعد",12,orange),55,48).setOnClickListener{shift(1)}
        val clock=put(label("ساعت  "+e.time,16,colors[1]),h=48)
        clock.setOnClickListener{
            val time=LocalTime.parse(record.time)
            TimePickerDialog(this@MainActivity,{_,h,m->
                record=record.copy(time=LocalTime.of(h,m).toString())
                clock.text="ساعت  "+record.time
                updateReport()
            },time.hour,time.minute,true).show()
        }
        val amount=put(panel(true),gap=8)
        val plus=amount.put(label("+",24,orange),48,52)
        val qty=amount.field("مقدار مصرف",e.qty.toString().removeSuffix(".0"))
        qty.gravity=Gravity.CENTER
        qty.layoutParams=LinearLayout.LayoutParams(0,dp(52),1f)
        val minus=amount.put(label("−",24,orange),48,52)
        fun bulk()=record.unit=="گرم" || record.unit.startsWith("میلی")
        val syncSlider=portionControls(qty,plus,minus,::bulk)
        val units=put(panel(true),gap=8)
        val preview=put(panel(c=light,p=12),gap=10)
        val previewTotals=Counters()
        val amounts=List(5){i->
            val row=preview.put(panel(true))
            row.put(label(names[i],15,center=false),0,34)
            row.put(label("",16,colors[i]),0,34)
        }
        fun update(){
            val dragging=syncSlider()
            val totals=record.copy(qty=qty.value()?:0.0).totals
            previewTotals.update(preview,totals.toDoubleArray(),if(dragging)0 else 190){v->
                amounts.forEachIndexed{i,label->label.display(fmt(v[i])+if(i==0)" کالری" else " گرم")}
            }
        }
        fun unitButtons(){
            units.removeAllViews()
            listOf(e.food.baseUnit,e.food.unit).distinct().forEachIndexed{i,u->
                val active=record.serving==(i==1)
                val title=if(i==0)u else u+" ("+fmt(e.food.size)+" گرم)"
                units.put(label(title,14,if(active)orange else gray).apply{background=shape(if(active)tint(orange) else light)},0,48,i*6).setOnClickListener{
                    if(!active){
                        record=record.copy(serving=i==1)
                        qty.setText(if(i==1)"1" else "100")
                        unitButtons()
                    }
                }
            }
        }
        unitButtons();qty.watch{update()};update()
        put(action(if(e.id==0L)"ثبت غذا" else "ذخیره تغییرات"){
            val n=qty.value()
            if(n==null || !validPortion(n,bulk()))message(if(bulk())"مقدار باید بین ۱ و ۴۰۰ باشد" else "مقدار باید بین ۰٫۱ و ۱۰ باشد")
            else{
                db.save(record.copy(qty=n))
                dialog.dismiss();day=record.reportDay;dataChanged();message("غذا ذخیره شد")
            }
        },h=54,gap=12)
        if(e.id>0)put(label("حذف از این روز",15,Color.RED),h=50).setOnClickListener{
            AlertDialog.Builder(this@MainActivity).setMessage("این وعده حذف شود؟").setNegativeButton("انصراف",null)
                .setPositiveButton("حذف"){_,_->
                    db.writableDatabase.delete("meals","id=?",arrayOf(e.id.toString()))
                    dialog.dismiss();dataChanged()
                }.show()
        }
    }
}


class StepPrivacy:Activity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        setContentView(TextView(this).apply{
            text="حریم خصوصی قدم‌ها\n\nبرنامه با اجازهٔ شما مجموع قدم‌های روز انتخاب‌شده را از Health Connect برای نمایش در داشبورد و ویجت می‌خواند. اگر دسترسی پس‌زمینه را بدهید، هنگام بسته بودن برنامه هم قدم‌های امروز به‌روز می‌شوند. آخرین تعداد قدم برای ویجت روی گوشی ذخیره می‌شود. این داده به سرور ارسال نمی‌شود. دسترسی را می‌توانید در تنظیمات Health Connect لغو کنید."
            textSize=18f
            gravity=Gravity.CENTER
            setPadding(48,80,48,80)
        })
    }
}
