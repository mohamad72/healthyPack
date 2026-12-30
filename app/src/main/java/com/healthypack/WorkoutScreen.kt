package com.healthypack

import android.app.*
import android.content.*
import android.graphics.*
import android.view.*
import android.widget.*
import java.time.LocalDate
import java.math.BigDecimal
import org.json.JSONObject
import kotlin.math.roundToInt

fun MainActivity.workouts()=prefs.getString("workouts",null)?.let{Workouts.read(JSONObject(it))}?:Workouts()
private fun MainActivity.storeBook(book:Workouts){
    prefs.edit().putString("workouts",book.json().toString()).apply()
}
private fun MainActivity.newPlan()=sheet("برنامه جدید"){dialog->
    var start=day
    val dateButton=put(label("شروع از "+date(start),15,colors[1]).apply{background=shape(light)},h=48,gap=8)
    dateButton.setOnClickListener{
        DatePickerDialog(this@newPlan,{_,y,m,d->
            start=LocalDate.of(y,m+1,d)
            dateButton.text="شروع از "+date(start)
        },start.year,start.monthValue-1,start.dayOfMonth).show()
    }
    put(action("کپی پرامپت ساخت JSON برای هوش مصنوعی"){
        val clipboard=getSystemService(ClipboardManager::class.java) ?: return@action
        clipboard.setPrimaryClip(ClipData.newPlainText("HealthyPack",workoutPrompt))
        message("پرامپت و نمونه JSON کپی شد")
    },h=46,gap=10)
    put(label("پرامپت را به هوش مصنوعی بده و پاسخ را اینجا بچسبان.",13,gray),h=36)
    val input=put(EditText(this@newPlan).apply{
        hint="متن JSON برنامه را اینجا بچسبانید"
        gravity=Gravity.TOP or Gravity.LEFT
        textDirection=View.TEXT_DIRECTION_LTR
        background=shape(light,14)
        textSize=14f
        setPadding(dp(12),dp(12),dp(12),dp(12))
        setOnTouchListener{v,e->
            if(v.canScrollVertically(1)||v.canScrollVertically(-1))
                v.parent.requestDisallowInterceptTouchEvent(e.actionMasked==MotionEvent.ACTION_MOVE || e.actionMasked==MotionEvent.ACTION_DOWN)
            false
        }
    },h=175)
    put(label("روز استراحت را با آرایه خالی مشخص کن.",13,gray),h=32)
    put(action("بررسی برنامه"){
        val plan=runCatching{parsePlan(input.text.toString(),start)}.getOrElse{
            message("نام برنامه، هفت روز هفته، نام‌های غیرتکراری و تعداد ست‌ها را مطابق نمونه بررسی کن.")
            return@action
        }
        val book=workouts()
        val updated=runCatching{book.withPlan(plan)}.getOrElse{message(it.message.orEmpty());return@action}
        val summary=plan.days.mapIndexed{i,m->workoutDays[i]+"  ·  "+if(m.isEmpty())"استراحت" else fmt(m.size)+" حرکت"}.joinToString("\n")
        val existing=book.plans.find{it.start==start}
        val notice=existing?.let{"\nجایگزین برنامه «"+it.name+"» می‌شود."}?:""
        AlertDialog.Builder(this@newPlan).setTitle(plan.name).setMessage("از "+date(start)+"\n\n"+summary+notice)
            .setNegativeButton("بازگشت",null).setPositiveButton("ذخیره برنامه"){_,_->
                storeBook(updated);dialog.dismiss();choose(start)
            }.show()
    },h=48,gap=6)
}
private fun MainActivity.editMove(plan:Plan,index:Int,move:Exercise)=sheet("ویرایش حرکت"){dialog->
    val title=field("نام حرکت",move.name,false)
    put(label("تعداد ست در "+workoutDays[index],14,gray,center=false),h=32)
    val sets=field("تعداد ست",move.sets.toString())
    put(label("تغییر نام برای همه روزهای همین برنامه اعمال می‌شود.",12,gray),h=34)
    put(action("ذخیره تغییرات"){
        val n=sets.value()
        if(n==null || n%1.0!=0.0){message("تعداد ست را با عدد صحیح وارد کن");return@action}
        val changed=runCatching{plan.edit(index,move.id,title.text.toString(),n.toInt())}.getOrElse{
            message("نام معتبر و غیرتکراری و ۱ تا ۱۰۰ ست وارد کن");return@action
        }
        storeBook(workouts().withPlan(changed));dialog.dismiss()
        render()
    },h=48)
}

private class LiftChart(val host:MainActivity,val weight:Boolean,val shade:Int):View(host){
    private val values=Counters()
    private val density=resources.displayMetrics.density
    private val line=if(weight)ChartLine(shade,density) else null
    private val bars=if(weight)null else ChartBar(shade,density)
    private var days=emptyList<LocalDate>()
    private var readings=doubleArrayOf()
    private var reveal=1f

    fun show(history:List<Lift>){
        val next=history.map{it.day}
        val fresh=days!=next
        if(fresh)values.clear()
        days=next
        if(history.isEmpty()){
            readings=doubleArrayOf()
            invalidate()
            return
        }
        // Normalize the target once. Recomputing min/max on every frame can flip
        // a whole line abruptly when the latest weight crosses a previous one.
        val points=DoubleArray(history.size){if(weight)history[it].kg else history[it].reps.toDouble()}
        val heights=chartHeights(points,weight)
        val data=points+heights
        values.update(this,data+1.0,if(fresh)480 else 320,data+0.0){v->
            readings=v
            reveal=v.last().toFloat()
            invalidate()
        }
    }
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=host.font;textAlign=Paint.Align.CENTER;textSize=host.dp(10).toFloat()}
    override fun onDraw(canvas:Canvas){
        pen.color=host.gray
        if(days.isEmpty()){canvas.drawText("بدون سابقه",width/2f,height*.55f,pen);return}
        val step=width.toFloat()/days.size
        val base=height-host.dp(8).toFloat()
        val top=host.dp(19).toFloat()
        fun level(i:Int)=base-readings[days.size+i].toFloat()*(base-top)
        fun progress(i:Int)=if(weight)(reveal*days.size-i).coerceIn(0f,1f) else reveal
        if(line!=null){
            line.path.rewind()
            line.path.moveTo(.5f*step,level(0))
            for(i in 1 until days.size){
                val t=progress(i)
                if(t<=0f)break
                val last=level(i-1)
                line.path.lineTo((i-.5f+t)*step,last+(level(i)-last)*t)
            }
            line.draw(canvas)
        }
        val barWidth=minOf(step*.62f,host.dp(18).toFloat())
        for(i in days.indices){
            val v=readings[i]
            val x=(i+.5f)*step
            val progress=progress(i)
            if(progress<=0f)continue
            val y=if(weight)level(i) else base+(level(i)-base)*reveal
            line?.marker(canvas,x,y,3f*density*progress)
            bars?.draw(canvas,x,barWidth,y,base)
            pen.color=shade
            pen.alpha=(255*progress).toInt()
            val label=host.fmt(if(weight)v else v.roundToInt())
            if(pen.measureText(label)<step-2)canvas.drawText(label,x,y-host.dp(6),pen)
        }
    }
}

fun MainActivity.workoutPage(page:LinearLayout)=with(page){
    calendar()
    val selected=day
    var book=workouts()
    val plan=book.active(selected)
    val moves=plan?.on(selected).orEmpty()
    val hero=put(panel(p=15,r=22),gap=12)
    hero.background=shape(Color.rgb(33,67,133),22,Color.rgb(21,122,167))
    val top=hero.put(panel(true))
    top.put(label(plan?.name?:"برنامه تمرین",19,white,center=false),0,40)
    top.put(label("＋ برنامه جدید",13,white).apply{background=shape(tint(white,36))},106,40)
        .setOnClickListener{newPlan()}
    val progress=hero.put(label("",14,white,center=false),h=36)
    val track=hero.put(Meter(this@workoutPage,white),h=6,gap=4)
    fun update(){
        val done=book.logs.count{it.day==selected}
        track.visibility=if(moves.isEmpty())View.GONE else View.VISIBLE
        if(moves.isEmpty()){
            exerciseCount.clear()
            progress.text=if(plan==null)"برای این تاریخ برنامه‌ای نداری" else "روز استراحت"
            return
        }
        val suffix=" حرکت ثبت شده   ·   "+fmt(moves.sumOf{it.sets})+" ست"
        exerciseCount.update(hero,doubleArrayOf(done.toDouble(),moves.size.toDouble()),420,
            doubleArrayOf(0.0,moves.size.toDouble())){v->
            progress.display(fmt(v[0].roundToInt())+" از "+fmt(v[1].roundToInt())+suffix)
            track.fraction=v[0]/v[1]
        }
    }
    update()
    book.plans.firstOrNull{it.start>selected}?.let{next->
        put(label("برنامه بعدی  ·  "+next.name+"  ·  "+date(next.start,"d MMMM")+"  ‹",14,colors[1]),h=44)
            .setOnClickListener{choose(next.start)}
    }
    if(plan==null){
        put(label("برنامه هفتگی را با متن JSON اضافه کن.",15,gray),h=60)
        put(action("وارد کردن برنامه"){newPlan()},h=50)
    }else{
        put(label("شروع برنامه  ·  "+date(plan.start,"d MMMM yyyy"),13,gray,center=false),h=38)
        if(moves.isEmpty()){
            val next=(1L..7L).map{selected.plusDays(it)}.firstOrNull{book.active(it)?.on(it)?.isNotEmpty()==true}
            next?.let{d->put(label("تمرین بعدی  ·  "+date(d,"EEEE d MMMM")+"  ‹",15,colors[1]).apply{background=shape(white)},h=58).setOnClickListener{choose(d)}}
        }
        moves.forEach{move->
            val box=put(card(p=12),gap=10)
            val heading=box.put(panel(true))
            heading.put(label(move.name,18,center=false),0,42)
            heading.put(label(fmt(move.sets)+" ست",13,colors[1]).apply{background=shape(tint(colors[1]))},56,32,5)
            heading.put(label("ویرایش",13,gray),58,44,4).setOnClickListener{editMove(plan,(selected.dayOfWeek.value+1)%7,move)}
            val info=box.put(label("",12,gray,center=false),h=26)
            val pair=box.put(panel(true),gap=6)
            val charts=mutableListOf<LiftChart>()
            val fields=List(2){i->
                val weight=i==1
                val color=if(weight)colors[1] else colors[3]
                val cell=pair.put(panel(c=tint(color,14),p=4,r=16),0,gap=i*8)
                cell.put(label(if(weight)"وزنه آخر (کیلوگرم)" else "تکرار ست آخر",13,color),h=30)
                val row=cell.put(panel(true))
                val plus=row.put(label("＋",20,color),36,46)
                val input=row.field("").apply{
                    layoutParams=LinearLayout.LayoutParams(0,dp(44),1f)
                    gravity=Gravity.CENTER;setPadding(0,0,0,0);background=shape(white,10)
                    contentDescription=move.name+if(weight)" وزن آخرین ست" else " تکرار آخرین ست"
                }
                val minus=row.put(label("−",22,color),36,46)
                fun step(sign:Int){
                    val v=BigDecimal.valueOf(input.value()?:0.0)+BigDecimal.valueOf(sign*(if(weight)0.5 else 1.0))
                    input.setText(v.coerceIn(BigDecimal.ZERO,BigDecimal(9999)).stripTrailingZeros().toPlainString())
                    input.setSelection(input.length())
                }
                plus.feedback();minus.feedback()
                plus.setOnClickListener{step(1)};minus.setOnClickListener{step(-1)}
                charts.add(cell.put(LiftChart(this@workoutPage,weight,color),h=70,gap=5))
                input
            }
            val buttons=box.put(panel(true),gap=10)
            val save=buttons.put(action("ثبت حرکت"){},0,46)
            val remove=buttons.put(label("حذف ثبت",13,gray),78,46,5)
            fun fill(){
                val history=book.history(move.id,selected).takeLast(6)
                val last=history.lastOrNull()
                val saved=last?.day==selected
                fields[0].setText((last?.reps?:0).toString())
                fields[1].setText(BigDecimal.valueOf(last?.kg?:0.0).stripTrailingZeros().toPlainString())
                info.text=when{
                    last==null->"اولین ثبت این حرکت"
                    saved->"ثبت شد  ·  "+date(selected,"d MMMM")+"  ·  "+fmt(history.size)+" جلسه اخیر"
                    else->"پیش‌فرض از "+date(last.day,"d MMMM")+"  ·  "+fmt(history.size)+" جلسه اخیر"
                }
                save.text=if(saved)"به‌روزرسانی" else "ثبت حرکت"
                save.background=shape(if(saved)colors[4] else orange,14)
                remove.visibility=if(saved)View.VISIBLE else View.GONE
                charts.forEach{chart->
                    chart.show(history)
                    chart.contentDescription=history.joinToString("، "){date(it.day,"d MMMM")+" "+if(chart.weight)fmt(it.kg)+" کیلوگرم" else fmt(it.reps)+" تکرار"}
                }
                if(box.isAttachedToWindow){
                    info.enter(y=dp(4).toFloat())
                    update()
                }
            }
            save.setOnClickListener{
                val reps=fields[0].value()
                val kg=fields[1].value()
                if(reps==null || reps%1!=0.0 || reps !in 1.0..9999.0 || kg==null || kg>9999){
                    message("تکرار باید عدد صحیح مثبت و وزن صفر یا بیشتر باشد. سقف هر دو ۹۹۹۹ است.")
                }else{
                    book=book.record(Lift(selected,move.id,reps.toInt(),kg))
                    storeBook(book);fill();message("حرکت ثبت شد")
                }
            }
            remove.setOnClickListener{
                AlertDialog.Builder(this@workoutPage).setMessage("ثبت "+move.name+" برای "+date(selected)+" حذف شود؟")
                    .setNegativeButton("انصراف",null).setPositiveButton("حذف"){_,_->
                        book=book.copy(logs=book.logs.filterNot{it.id==move.id && it.day==selected})
                        storeBook(book);fill()
                    }.show()
            }
            fill()
        }
    }
}
