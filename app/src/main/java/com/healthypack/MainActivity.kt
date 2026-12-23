package com.healthypack

import android.app.*
import android.health.connect.*
import android.health.connect.datatypes.StepsRecord
import android.os.OutcomeReceiver
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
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
    var day=LocalDate.now()
    var trends=false
    var nutrition=false
    var trendA=0
    var trendB=-1
    var trendLength=30
    var metric=0
    val days get()=week(day)
    val goals get()=listOf(2200,165,240,70,30,8000).mapIndexed{i,v->prefs.getFloat("g$i",v.toFloat()).toDouble()}
    val fa=Locale.forLanguageTag("fa-IR-u-ca-persian")
    fun date(d:LocalDate,pattern:String="EEEE، d MMMM yyyy")=
        android.icu.text.SimpleDateFormat(pattern,fa).format(java.util.Date.from(d.atTime(12,0).atZone(ZoneId.systemDefault()).toInstant()))
    fun fmt(n:Number)=java.text.DecimalFormat("#,##0.#",java.text.DecimalFormatSymbols(fa)).format(n)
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
        setOnClickListener{fn()}
    }
    fun bar(c:Int,f:Double)=View(this).apply{
        background=object:android.graphics.drawable.Drawable(){
            val paint=Paint(1)
            override fun draw(canvas:Canvas){
                val rect=RectF(bounds)
                paint.color=tint(gray,32)
                canvas.drawRoundRect(rect,15f,15f,paint)
                rect.right*=f.coerceIn(0.0,1.0).toFloat()
                paint.color=c
                canvas.drawRoundRect(rect,15f,15f,paint)
            }
            override fun setAlpha(a:Int){}
            override fun setColorFilter(f:ColorFilter?){}
            override fun getOpacity()=PixelFormat.TRANSLUCENT
        }
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        Thread {
            val loaded=runCatching{parseCatalog(catalogFile.readFully().decodeToString())}.getOrNull()
            if(loaded!=null)runOnUiThread{if(imported.isEmpty())imported=loaded}
        }.start()
        state?.let{day=LocalDate.parse(it.getString("day"));nutrition=it.getBoolean("tab");metric=it.getInt("metric")}
        render()
        window.insetsController?.setSystemBarsAppearance(24,24)
    }
    override fun onSaveInstanceState(out:Bundle){
        super.onSaveInstanceState(out)
        out.putString("day",day.toString());out.putBoolean("tab",nutrition);out.putInt("metric",metric)
    }
    private val readSteps="android.permission.health.READ_STEPS"
    private fun canReadSteps()=checkSelfPermission(readSteps)==android.content.pm.PackageManager.PERMISSION_GRANTED
    private var updateSteps:()->Unit={}
    override fun onResume(){
        super.onResume()
        updateSteps()
    }
    private fun connectSteps(manual:Int){
        val options=if(canReadSteps()) "تازه‌سازی قدم‌ها" else "اتصال به Health Connect"
        AlertDialog.Builder(this).setTitle("قدم‌های روز")
            .setMessage("مجموع قدم‌های روز از Health Connect خوانده می‌شود. برنامهٔ سلامتی گوشی باید قدم‌ها را آنجا ذخیره کند. اگر داده‌ای نبود، عدد دستی نمایش داده می‌شود.")
            .setPositiveButton(options){_,_->
                if(canReadSteps())updateSteps() else requestPermissions(arrayOf(readSteps),91)
            }.setNegativeButton("ثبت دستی"){_,_->stepDialog(manual)}.show()
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==91){
            if(canReadSteps())updateSteps() else message("دسترسی خواندن قدم‌ها داده نشد")
        }
    }
    fun choose(d:LocalDate){day=d;render()}
    fun render(){
        updateSteps={}
        val root=panel(c=Color.rgb(251,252,254))
        root.setOnApplyWindowInsetsListener{v,i->
            val safe=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);i
        }
        val scroll=ScrollView(this)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val page=panel(p=16)
        scroll.addView(page)
        val head=page.put(panel(true))
        val title=head.put(panel(),0)
        title.put(label(if(trends)"روند  📈" else if(nutrition)"تغذیه  🍴" else "امروز  📊",26,center=false),h=40)
        title.put(label(date(day),15,gray,center=false),h=26)
        title.setOnClickListener{choose(LocalDate.now())}
        if(!nutrition && !trends){
            head.put(label("☀",24,orange).apply{
                background=shape(white).apply{setStroke(dp(1),tint(gray,32))}
                contentDescription="آب‌وهوای ساعتی تجریش در Weather Channel"
                setOnClickListener{
                    val intent=Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://weather.com/ir/tehran/tehran/locality/tajrish/hourbyhour"))
                    try{startActivity(intent)}catch(_:ActivityNotFoundException){message("مرورگری برای باز کردن آب‌وهوا پیدا نشد")}
                }
            },48,48,8)
        }
        head.put(icon("gear",ink,24).apply{background=shape(white).apply{setStroke(dp(1),tint(gray,32))};contentDescription="تنظیمات";setOnClickListener{settings()}},48,48)
        val records=db.entries(days)
        val today=records.filter{it.day==day}
        val sums=List(5){i->today.sumOf{it.totals[i]}}
        if(trends) page.trendsPage() else if(nutrition) page.details(records,today,sums) else page.dashboard(sums)
        val dock=root.put(panel(true,p=16))
        val nav=dock.put(panel(true,white,5,40,6),0,68)
        listOf("home" to "امروز","bowl" to "تغذیه","gym" to "تمرین","trend" to "روند").forEachIndexed{i,(icon,name)->
            val active=i==if(trends)3 else if(nutrition)1 else 0
            val tab=nav.put(panel(c=if(active)tint(orange,36) else white,r=40),0,-1)
            tab.put(icon(icon,if(active)orange else gray,23),h=29)
            tab.put(label(name,14,if(active)orange else gray),h=24)
            if(i!=2)tab.setOnClickListener{trends=i==3;nutrition=i==1;render()}
        }
        dock.put(label("🍌",28).apply{setTextColor(white);setOnClickListener{search()}}.apply{background=shape(Color.rgb(255,154,22),40,Color.rgb(255,71,0));elevation=dp(1).toFloat();contentDescription="ثبت غذا"},68,68,12)
        setContentView(root)
    }
    fun LinearLayout.calendar(){
        val controls=put(panel(true),gap=4)
        listOf("هفته قبل","امروز","هفته بعد").forEachIndexed{i,s->
            controls.put(label(s,12,if(i==1)orange else gray),0,40).setOnClickListener{choose(if(i==1)LocalDate.now() else day.plusWeeks(i-1L))}
        }
        val row=put(panel(true))
        days.forEachIndexed{i,d->
            val active=d==day
            val cell=row.put(panel(),0,gap=if(i==0)0 else 4)
            val box=cell.put(panel(c=if(active)orange else light,p=3,r=14))
            val c=if(active)white else ink
            box.put(label(date(d,"EEEE"),12,c),h=21)
            box.put(label(date(d,"d"),18,c),h=27)
            cell.put(label(if(active)"━━" else "",10,orange),h=10)
            cell.setOnClickListener{choose(d)}
        }
    }
    private val trendNames=listOf("وزن (کیلوگرم)","چربی بدن (٪)","عضله (٪)","پروتئین بدن (٪)","استخوان (٪)","BMI", "سوخت‌وساز پایه (کالری)","آب بدن (٪)","توده بدون چربی (کیلوگرم)","AMR (کالری)","چربی زیرپوستی (کیلوگرم)","عضله اسکلتی (کیلوگرم)","شاخص چربی احشایی", "قدم‌ها", "کالری مصرفی", "پروتئین مصرفی (گرم)", "کربوهیدرات (گرم)", "چربی مصرفی (گرم)", "فیبر (گرم)")
    fun LinearLayout.trendsPage(){
        val controls=put(card(),gap=12)
        controls.put(label("شاخص‌ها و مقایسه",18,center=false),h=40)
        fun selector(index:Int){
            val selected=if(index==0)trendA else trendB
            controls.put(label((if(index==0)"نمودار اول  ·  " else "نمودار دوم  ·  ")+(if(selected<0)"انتخاب نشده" else trendNames[selected])+"  ▾",15,if(index==0)colors[1] else orange),h=48).setOnClickListener{
                val choices=(if(index==1)listOf("بدون مقایسه") else emptyList())+trendNames
                AlertDialog.Builder(this@MainActivity).setTitle("انتخاب شاخص").setItems(choices.toTypedArray()){_,n->
                    if(index==0)trendA=n else trendB=n-1
                    render()
                }.show()
            }
        }
        selector(0);selector(1)
        val periods=controls.put(panel(true))
        listOf(7,30,90).forEach { n->periods.put(label(fmt(n)+" روز",14,if(n==trendLength)orange else gray),0,44).setOnClickListener{trendLength=n;render()} }
        val arrows=controls.put(panel(true))
        arrows.put(label("بازه قبل",14,gray),0,44).setOnClickListener{choose(day.minusDays(trendLength.toLong()))}
        arrows.put(label("تا "+date(day,"d MMM yyyy"),13),0,44).setOnClickListener{choose(LocalDate.now())}
        arrows.put(label("بازه بعد",14,gray),0,44).setOnClickListener{choose(day.plusDays(trendLength.toLong()))}
        val selected=day
        val dates=List(trendLength){selected.minusDays((trendLength-1-it).toLong())}
        val entries=db.entries(dates).groupBy{it.day}
        val scaleRows=db.scaleRows(dates.first(),dates.last())
        val steps=mutableMapOf<LocalDate,Long>()
        dates.forEach{ d->prefs.getInt("steps$d",-1).takeIf{it>=0}?.let{steps[d]=it.toLong()} }
        val chart=put(card(),gap=12)
        chart.put(label("هر نقطه نشان‌دهنده یک روز است",13,gray,center=false),h=36)
        val display=chart.put(object:View(this@MainActivity){
            override fun onDraw(canvas:Canvas){
                super.onDraw(canvas)
                val paint=Paint(1).apply{strokeWidth=dp(2).toFloat();textSize=dp(10).toFloat()}
                val left=dp(12).toFloat();val right=width-dp(12).toFloat();val top=dp(30).toFloat();val bottom=height-dp(28).toFloat()
                paint.color=Color.LTGRAY
                for(i in 0..4){val y=top+(bottom-top)*i/4;canvas.drawLine(left,y,right,y,paint)}
                fun drawSeries(index:Int,color:Int,side:Boolean){
                    if(index<0)return
                    val vals=dates.map{d->
                        when {
                            index<13 -> scaleRows[d]?.split(',')?.getOrNull(index+1)?.trim()?.trim('"')?.replace(Regex("[^0-9.\\-]"),"")?.toDoubleOrNull()
                            index==13 -> steps[d]?.toDouble()
                            else -> entries[d]?.sumOf{it.totals[index-14]}
                        }
                    }
                    val available=vals.filterNotNull()
                    if(available.isEmpty())return
                    var min=available.minOrNull()!!;var max=available.maxOrNull()!!
                    if(max==min){min-=1;max+=1}
                    paint.color=color;paint.style=Paint.Style.FILL
                    canvas.drawText(fmt(max),if(side)width-dp(55).toFloat() else left,top-dp(8),paint)
                    canvas.drawText(fmt(min),if(side)width-dp(55).toFloat() else left,bottom+dp(14),paint)
                    var previous:Pair<Float,Float>?=null
                    vals.forEachIndexed{i,v->
                        if(v==null){previous=null;return@forEachIndexed}
                        val x=left+(right-left)*i/(dates.size-1).coerceAtLeast(1)
                        val y=bottom-((v-min)/(max-min)).toFloat()*(bottom-top)
                        previous?.let{canvas.drawLine(it.first,it.second,x,y,paint)}
                        canvas.drawCircle(x,y,dp(2).toFloat(),paint);previous=x to y
                    }
                }
                drawSeries(trendA,colors[1],false);drawSeries(trendB,orange,true)
            }
        },h=230)
        val axis=chart.put(panel(true))
        axis.put(label(date(dates.last(),"d MMM"),12,gray),0,30)
        axis.put(label(date(dates.first(),"d MMM"),12,gray),0,30)
        chart.put(label("هر شاخص با مقیاس رنگ خودش نمایش داده می‌شود",12,gray),h=35)
        if(scaleRows.isEmpty() && entries.isEmpty() && steps.isEmpty())chart.put(label("برای این بازه داده‌ای ثبت نشده است",14,gray),h=45)
        if((trendA==13 || trendB==13) && canReadSteps()){
            val manager=getSystemService(HealthConnectManager::class.java)
            if(manager!=null)dates.forEach{d->
                val zone=ZoneId.systemDefault()
                val range=TimeInstantRangeFilter.Builder().setStartTime(d.atStartOfDay(zone).toInstant()).setEndTime(d.plusDays(1).atStartOfDay(zone).toInstant()).build()
                val type=StepsRecord.STEPS_COUNT_TOTAL
                val request=AggregateRecordsRequest.Builder<Long>(range).addAggregationType(type).build()
                try{manager.aggregate(request,mainExecutor,object:OutcomeReceiver<AggregateRecordsResponse<Long>,HealthConnectException>{
                    override fun onResult(result:AggregateRecordsResponse<Long>){result.get(type)?.let{steps[d]=it;display.invalidate()}}
                    override fun onError(error:HealthConnectException){}
                })}catch(_:RuntimeException){}
            }
        }
        if(trendA==13 || trendB==13)chart.put(label(if(canReadSteps())"قدم‌ها از Health Connect و ثبت دستی خوانده می‌شوند" else "برای قدم‌های خودکار از صفحه امروز اتصال را فعال کنید",12,gray),h=42)
    }
    fun LinearLayout.dashboard(s:List<Double>){
        calendar()
        val g=goals
        val hero=put(panel(true,p=12),h=148,gap=5)
        hero.background=shape(Color.rgb(255,164,45),23,Color.rgb(255,74,0))
        val remaining=g[0]-s[0]
        val side=hero.put(panel(),92)
        side.put(label(fmt(abs(remaining)),28,white),h=43)
        side.put(label("کالری",15,white),h=24)
        side.put(label(if(remaining<0)"اضافه" else "باقی‌مانده",15,white),h=25)
        hero.put(View(this@MainActivity).apply{setBackgroundColor(tint(white,160))},1,80)
        val gauge=hero.put(object:FrameLayout(this@MainActivity){
            val paint=Paint(1).apply{style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND}
            init{setWillNotDraw(false)}
            override fun onDraw(canvas:Canvas){
                val radius=min(width*.42f,height*.81f)
                val x=width/2f
                val y=height*.91f
                val arc=RectF(x-radius,y-radius,x+radius,y+radius)
                paint.strokeWidth=dp(14).toFloat()
                paint.color=tint(white,90)
                canvas.drawArc(arc,180f,180f,false,paint)
                paint.color=white
                val angle=180f*(s[0]/g[0]).coerceAtMost(1.0).toFloat()
                canvas.drawArc(arc,180f,angle,false,paint)
                val a=Math.toRadians(angle.toDouble())
                paint.strokeWidth=dp(4).toFloat()
                canvas.drawCircle(x-radius*cos(a).toFloat(),y-radius*sin(a).toFloat(),dp(9).toFloat(),paint)
            }
        },0,-1)
        val center=panel()
        center.put(label("♨",21,white),h=22)
        center.put(label(fmt(s[0]),30,white),h=39)
        center.put(label("از "+fmt(g[0])+" کالری",13,white),h=23)
        gauge.addView(center,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM).apply{setMargins(dp(28),0,dp(28),0)})
        listOf(listOf(2,1),listOf(4,3)).forEach{pair->
            val row=put(panel(true),gap=12)
            pair.forEachIndexed{j,i->
                val box=row.put(card(p=10),0,gap=j*10)
                val line=box.put(panel(true))
                val values=line.put(panel(),0)
                values.put(label(names[i],15,center=false),h=24)
                values.put(label(fmt(s[i])+" از "+fmt(g[i])+" گرم",13,gray,center=false),h=23)
                line.put(label(symbols[i],21).apply{background=shape(tint(colors[i]),22)},38,38,3)
                val progress=box.put(panel(true),gap=3)
                val f=s[i]/g[i]
                progress.put(label(fmt(f*100)+"٪",12,colors[i]),43,20)
                progress.put(bar(colors[i],f),0,7,5)
                box.setOnClickListener{metric=i;nutrition=true;trends=false;render()}
            }
        }
        val activity=put(panel(true),gap=12)
        val steps=activity.put(panel(c=Color.rgb(234,250,242),p=10),0)
        val selected=day
        val manual=prefs.getInt("steps$selected",-1)
        val heading=steps.put(label("قدم‌ها   👟",16),h=29)
        val total=steps.put(label("",14,colors[5]),h=30)
        val progress=steps.put(bar(colors[5],0.0),h=7,gap=6)
        fun showCount(auto:Long?,status:String){
            val n=auto?:manual.toLong()
            heading.text=if(auto!=null)"قدم‌ها · خودکار" else if(manual>=0)"قدم‌ها · دستی" else "قدم‌ها   👟"
            total.text=if(n<0)status else fmt(n)+" از "+fmt(g[5])+"  ·  "+fmt(n*100.0/g[5])+"٪"
            progress.background=bar(colors[5],n/g[5]).background
        }
        steps.setOnClickListener{connectSteps(manual)}
        var generation=0
        updateSteps=refresh@{
            val token=++generation
            if(!canReadSteps()){showCount(null,"اتصال قدم‌شمار");return@refresh}
            val manager=getSystemService(HealthConnectManager::class.java)
            if(manager==null){showCount(null,"سرویس در دسترس نیست");return@refresh}
            val zone=ZoneId.systemDefault()
            val range=TimeInstantRangeFilter.Builder().setStartTime(selected.atStartOfDay(zone).toInstant())
                .setEndTime(selected.plusDays(1).atStartOfDay(zone).toInstant()).build()
            val type=StepsRecord.STEPS_COUNT_TOTAL
            val request=AggregateRecordsRequest.Builder<Long>(range).addAggregationType(type).build()
            try{
                manager.aggregate(request,mainExecutor,object:OutcomeReceiver<AggregateRecordsResponse<Long>,HealthConnectException>{
                    override fun onResult(result:AggregateRecordsResponse<Long>){
                        if(token==generation && canReadSteps())showCount(result.get(type),"داده‌ای ثبت نشده")
                    }
                    override fun onError(error:HealthConnectException){
                        if(token==generation)showCount(null,"خطا در خواندن قدم‌ها")
                    }
                })
            }catch(e:RuntimeException){showCount(null,"خطا در اتصال")}
        }
        updateSteps()
        val workout=activity.put(panel(c=Color.rgb(235,245,255),p=10),0,gap=10)
        workout.put(label("تمرین   🏋️",16),h=31)
        workout.put(label("بدون برنامه",14,gray),h=41)
        val body=put(card(),gap=12)
        body.put(label("ترکیب بدن",19,center=false),h=32)
        val m=db.latest(day)
        if(m==null){
            body.put(label("ورود فایل ترازو از تنظیمات  ‹",14,gray,center=false),h=48).setOnClickListener{settings()}
        }else{
            body.put(label("وزن "+fmt(m.kg)+" کیلوگرم  ·  "+date(m.day,"d MMMM yyyy"),14,gray,center=false),h=30)
            val row=body.put(panel(true),gap=8)
            listOf("چربی بدن" to m.fat,"توده بدون چربی" to 100-m.fat).forEachIndexed{i,(name,value)->
                val c=if(i==0)orange else colors[4]
                val cell=row.put(panel(c=tint(c),p=8),0,gap=i*8)
                cell.contentDescription=name+" "+fmt(value)+" درصد"
                cell.put(icon(if(i==0)"fat" else "meat",null,47),h=52)
                cell.put(label(fmt(value)+"٪",23,c),h=36)
            }
        }
    }
    fun LinearLayout.details(all:List<Entry>,today:List<Entry>,s:List<Double>){
        val g=goals
        val selectors=put(panel(true),gap=12)
        for(i in 0..4){
            val col=selectors.put(card(p=9),0,gap=if(i==0)0 else 5)
            if(metric==i)col.background=shape(Color.rgb(250,252,255),16).apply{setStroke(dp(1),this@MainActivity.colors[i]);setColor(lightShade(this@MainActivity.colors[i]))}
            col.put(label(symbols[i],21),h=30)
            col.put(label(names[i],12),h=22)
            col.put(label(fmt(s[i]),17),h=27)
            col.put(label("از "+fmt(g[i]),12,gray),h=22)
            col.put(bar(colors[i],s[i]/g[i]),h=6,gap=5)
            col.setOnClickListener{metric=i;render()}
        }
        val i=metric
        val c=colors[i]
        val unit=if(i==0)" کالری" else " گرم"
        val chart=put(card(p=10),gap=14)
        val heading=chart.put(panel(true))
        heading.put(label(names[i]+" هفتگی",17,center=false),0,34)
        heading.put(label("هدف "+fmt(g[i])+unit,13,c).apply{background=shape(tint(c))},0,32)
        val values=days.map{d->all.filter{it.day==d}.takeIf{it.isNotEmpty()}?.sumOf{it.totals[i]}}
        val top=max(g[i],values.filterNotNull().maxOrNull()?:0.0)
        val plot=chart.put(FrameLayout(this@MainActivity),h=164,gap=8)
        val columns=panel(true)
        plot.addView(columns,FrameLayout.LayoutParams(-1,-1))
        days.forEachIndexed{j,d->
            val column=columns.put(panel(),0,-1)
            column.gravity=Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            val v=values[j]
            column.put(label(v?.let{fmt(it)}?:"—",12,if(day==d)c else gray),h=24)
            column.put(View(this@MainActivity).apply{background=shape(if(v==null)light else if(day==d)c else tint(c,95),9)},28,max(2,((v?:0.0)*108/top).roundToInt()))
            column.put(label(date(d,"EEEE"),11,if(day==d)c else ink),h=26)
            column.setOnClickListener{choose(d)}
        }
        plot.addView(object:View(this@MainActivity){
            override fun onDraw(canvas:Canvas){
                val y=height-dp(26)-dp(108)*(g[i]/top).toFloat()
                canvas.drawLine(0f,y,width.toFloat(),y,Paint(1).apply{color=c;strokeWidth=dp(1).toFloat();pathEffect=DashPathEffect(floatArrayOf(14f,10f),0f)})
            }
        },FrameLayout.LayoutParams(-1,-1))
        val summary=put(panel(true,tint(c),8),gap=12)
        val delta=g[i]-s[i]
        listOf((if(delta<0)"بیشتر از هدف" else "باقی‌مانده تا هدف") to abs(delta),"مصرف روز" to s[i]).forEach{(n,v)->
            val box=summary.put(panel(),0)
            box.put(label(fmt(v)+unit,17,c),h=30)
            box.put(label(n,13,gray),h=23)
        }
        calendar()
        val list=put(card(),gap=5)
        list.put(label("غذاهای روز   ·   "+fmt(today.size)+" مورد",17,center=false),h=32)
        if(today.isEmpty())list.put(label("برای ثبت اولین غذا، روی دکمه موز بزنید",14,gray,false),h=58).setOnClickListener{search()}
        today.forEach{e->
            list.put(View(this@MainActivity).apply{setBackgroundColor(light)},h=1)
            val row=list.put(panel(true),h=55)
            row.put(label(e.time.map{if(it.isDigit())'۰'+it.digitToInt() else it}.joinToString(""),12,gray),43)
            row.put(label(e.food.name,14),0)
            row.put(label(fmt(e.qty)+" "+e.unit,12,gray),0)
            row.put(label(fmt(e.totals[i])+unit,13,c).apply{background=shape(tint(c))},0,32)
            row.setOnClickListener{edit(e)}
        }
    }
    fun lightShade(c:Int)=Color.rgb(232+Color.red(c)/12,232+Color.green(c)/12,232+Color.blue(c)/12)
    fun message(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    fun sheet(title:String,content:LinearLayout.(Dialog)->Unit){
        val dialog=Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box=panel(p=18)
        val head=box.put(panel(true))
        head.put(label(title,21,center=false),0,48)
        head.put(label("×",24,gray),48,48).setOnClickListener{dialog.dismiss()}
        box.content(dialog)
        dialog.setContentView(ScrollView(this).apply{addView(box)})
        dialog.window!!.apply{
            setBackgroundDrawable(shape(white,24))
            setGravity(Gravity.BOTTOM)
            setLayout(-1,-2)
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
            else{prefs.edit().putInt("steps$day",n.toInt()).apply();dialog.dismiss();render()}
        },h=52,gap=12)
    }
    fun settings()=sheet("هدف‌های روزانه"){dialog->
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
                editor.apply();dialog.dismiss();render()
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
        if(requestCode!=11)return
        Thread{
            val result=runCatching{contentResolver.openInputStream(uri)!!.bufferedReader().useLines{db.importScale(it)}}
            runOnUiThread{
                if(!isDestroyed){
                    result.onSuccess{message(fmt(it)+" اندازه‌گیری خوانده شد");render()}
                        .onFailure{message("فایل ترازو خوانده نشد. قالب تاریخ، وزن و درصد چربی را بررسی کنید.")}
                }
            }
        }.start()
    }
    fun customFoods()=prefs.getStringSet("custom",emptySet()).orEmpty().map{line->
        Food(line.substringBefore('|'),line.substringAfter('|').split(',').map(String::toDouble))
    }
    fun search()=sheet("ثبت غذا"){dialog->
        val query=field("جست‌وجوی غذا",numeric=false)
        put(label("＋ تعریف غذای جدید",15,orange),h=50).setOnClickListener{dialog.dismiss();custom()}
        val list=put(panel())
        val catalog=imported+(customFoods()+foods).map{CatalogItem(emptyList(),listOf(it))}
        fun key(s:String)=s.replace('ي','ی').replace('ك','ک').replace(" ","").replace("‌","")
        fun refresh(){
            list.removeAllViews()
            val term=key(query.text.toString())
            val matches=catalog.filter{item->(item.aliases+item.options.first().name).any{key(it).contains(term)}}
            fun page(start:Int){
            matches.drop(start).take(30).forEach{item->
                val food=item.options.first()
                val row=list.put(panel(true),h=51)
                row.put(label(food.name,15,center=false),0)
                row.put(label(if(food.baseUnit=="گرم")fmt(food.values.first())+" کالری در ۱۰۰ گرم" else fmt(food.values.first()/100)+" کالری در هر "+food.baseUnit,12,gray),0)
                row.setOnClickListener{
                    dialog.dismiss()
                    fun select(f:Food){
                        edit(Entry(0,day,LocalTime.now().toString().take(5),f,if(f.baseUnit=="گرم" || f.baseUnit.startsWith("میلی"))100.0 else 1.0,false))
                    }
                    if(item.options.size==1)select(food)
                    else sheet("واحد مصرف"){picker->
                        item.options.forEach{f->put(label(f.unit,16,colors[1]),h=52).setOnClickListener{picker.dismiss();select(f)}}
                    }
                }
            }
            if(start+30<matches.size)list.put(label("نمایش بیشتر",15,orange),h=52).setOnClickListener{list.removeView(it);page(start+30)}
            }
            page(0)
            if(list.childCount==0)list.put(label("غذایی پیدا نشد",14,gray),h=48)
        }
        query.watch{refresh()};refresh()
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
                edit(Entry(0,day,LocalTime.now().toString().take(5),Food(title,values),100.0,false))
            }
        },h=52,gap=14)
    }
    fun edit(e:Entry)=sheet(e.food.name){dialog->
        var record=e
        val whenRow=put(panel(true))
        val dateLabel=whenRow.put(label(date(e.day),14),0,48)
        fun shift(n:Long){
            record=record.copy(day=record.day.plusDays(n))
            dateLabel.text=date(record.day)
        }
        whenRow.put(label("روز قبل",12,orange),55,48).setOnClickListener{shift(-1)}
        whenRow.put(label("روز بعد",12,orange),55,48).setOnClickListener{shift(1)}
        val clock=put(label("ساعت  "+e.time,16,colors[1]),h=48)
        clock.setOnClickListener{
            val time=LocalTime.parse(record.time)
            TimePickerDialog(this@MainActivity,{_,h,m->
                record=record.copy(time=LocalTime.of(h,m).toString())
                clock.text="ساعت  "+record.time
            },time.hour,time.minute,true).show()
        }
        val qty=field("مقدار مصرف",e.qty.toString().removeSuffix(".0"))
        val units=put(panel(true),gap=8)
        val preview=put(panel(c=light,p=12),gap=10)
        fun update(){
            preview.removeAllViews()
            val totals=record.copy(qty=qty.value()?:0.0).totals
            totals.forEachIndexed{i,v->
                val row=preview.put(panel(true))
                row.put(label(names[i],15,center=false),0,34)
                row.put(label(fmt(v)+if(i==0)" کالری" else " گرم",16,colors[i]),0,34)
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
            if(n==null || n<0.01)message("مقدار مصرف را وارد کنید")
            else{
                db.save(record.copy(qty=n))
                dialog.dismiss();choose(record.day);message("غذا ذخیره شد")
            }
        },h=54,gap=12)
        if(e.id>0)put(label("حذف از این روز",15,Color.RED),h=50).setOnClickListener{
            AlertDialog.Builder(this@MainActivity).setMessage("این وعده حذف شود؟").setNegativeButton("انصراف",null)
                .setPositiveButton("حذف"){_,_->
                    db.writableDatabase.delete("meals","id=?",arrayOf(e.id.toString()))
                    dialog.dismiss();render()
                }.show()
        }
    }
}


class StepPrivacy:Activity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        setContentView(TextView(this).apply{
            text="حریم خصوصی قدم‌ها\n\nبرنامه با اجازهٔ شما مجموع قدم‌های روز انتخاب‌شده را از Health Connect برای نمایش در داشبورد می‌خواند. این داده به سرور ارسال نمی‌شود. دسترسی را می‌توانید در تنظیمات Health Connect لغو کنید."
            textSize=18f
            gravity=Gravity.CENTER
            setPadding(48,80,48,80)
        })
    }
}
