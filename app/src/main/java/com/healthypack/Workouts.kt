package com.healthypack

import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

val workoutDays=listOf("شنبه","یکشنبه","دوشنبه","سه‌شنبه","چهارشنبه","پنجشنبه","جمعه")
const val workoutExample="""{
  "name": "برنامه هفتگی",
  "days": {
    "شنبه": [{"name":"اسکوات","sets":3},{"name":"پرس سینه","sets":3}],
    "یکشنبه": [],
    "دوشنبه": [{"name":"قایقی","sets":3}],
    "سه‌شنبه": [],
    "چهارشنبه": [{"name":"اسکوات","sets":4}],
    "پنجشنبه": [],
    "جمعه": []
  }
}"""

const val workoutPrompt="""برنامه تمرینی هفتگی من را برای ورود به HealthyPack به JSON تبدیل کن. اگر هنوز برنامه‌ام را نداری، اول از من بخواه آن را بفرستم. اگر روز یا تعداد ست مشخص نیست، قبل از ساخت خروجی سؤال کن.
در پاسخ نهایی فقط یک شیء JSON معتبر بده، بدون توضیح یا حصار کد. از کلیدهای نمونه و دقیقاً همان هفت نام روز استفاده کن. نمونه فقط برای نمایش قالب است.
نام برنامه و نام هر حرکت باید بین ۱ تا ۱۰۰ نویسه باشد. برای روز استراحت [] بگذار. حداقل یک روز تمرین داشته باشد. در هر روز حداکثر ۴۰ حرکت به ترتیب اجرا بنویس. هر حرکت را در یک روز فقط یک بار بیاور و ست‌هایش را جمع کن. نام یک حرکت در روزهای مختلف باید یکسان باشد.
برای هر حرکت فقط name و sets را بنویس. sets تعداد ست است، عدد صحیح 1 تا 100 با رقم انگلیسی و بدون گیومه. مثلاً برای سه ست ده‌تایی مقدار sets برابر 3 است. وزن، تعداد تکرار، تاریخ و شناسه را ننویس.
$workoutExample"""

private fun normalized(s:String)=s.replace(" ","").replace("‌","").replace('ي','ی').replace('ك','ک').lowercase()
private fun JSONObject.title()=(get("name") as? String)?.trim()?.takeIf{it.length in 1..100}
    ?:error("نام برنامه و حرکت‌ها باید بین ۱ تا ۱۰۰ حرف باشد")
private fun JSONObject.whole(key:String,max:Int):Int{
    val n=(get(key) as? Number)?.toDouble()?:error("عدد لازم است")
    require(n in 1.0..max.toDouble() && n==n.toInt().toDouble())
    return n.toInt()
}

data class Exercise(val id:String,val name:String,val sets:Int)
data class Plan(val start:LocalDate,val name:String,val days:List<List<Exercise>>){
    fun on(d:LocalDate)=days[(d.dayOfWeek.value+1)%7]
    fun edit(index:Int,id:String,title:String,sets:Int):Plan{
        require(title.trim().length in 1..100 && sets in 1..100)
        val moves=days[index]
        require(moves.none{it.id!=id && normalized(it.name)==normalized(title)})
        return copy(days=days.mapIndexed{i,list->list.map{move->
            if(move.id!=id)move else move.copy(name=title.trim(),sets=if(i==index)sets else move.sets)
        }})
    }
    fun json()=JSONObject().put("name",name).put("start",start.toString()).put("days",JSONObject().apply{
        days.forEachIndexed{i,moves->put(workoutDays[i],JSONArray().apply{
            moves.forEach{put(JSONObject().put("name",it.name).put("sets",it.sets).put("id",it.id))}
        })}
    })
}

fun parsePlan(text:String,start:LocalDate):Plan{
    require(text.length<=100000)
    val raw=text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    return readPlan(JSONObject(raw),start)
}
private fun readPlan(root:JSONObject,start:LocalDate):Plan{
    val raw=root.getJSONObject("days")
    val keys=raw.keys().asSequence().associateBy(::normalized)
    require(raw.length()==7 && keys.keys==workoutDays.map(::normalized).toSet())
    val days=workoutDays.map{day->
        val a=raw.getJSONArray(keys.getValue(normalized(day)))
        require(a.length()<=40)
        val list=List(a.length()){i->
            val o=a.getJSONObject(i)
            val name=o.title()
            val id=if(o.has("id"))(o.get("id") as String).trim() else normalized(name)
            require(id.length in 1..100)
            Exercise(id,name,o.whole("sets",100))
        }
        require(list.distinctBy{it.id}.size==list.size && list.distinctBy{normalized(it.name)}.size==list.size)
        list
    }
    require(days.any{it.isNotEmpty()})
    require(days.flatten().groupBy{it.id}.values.all{group->group.distinctBy{normalized(it.name)}.size==1})
    return Plan(start,root.title(),days)
}

data class Lift(val day:LocalDate,val id:String,val reps:Int,val kg:Double){
    init { require(reps in 1..9999 && kg in 0.0..9999.0 && id.length in 1..100) }
}
data class Workouts(val plans:List<Plan> = emptyList(),val logs:List<Lift> = emptyList()){
    fun active(day:LocalDate)=plans.lastOrNull{it.start<=day}
    fun history(id:String,until:LocalDate)=logs.filter{it.id==id && it.day<=until}.sortedBy{it.day}
    fun record(lift:Lift)=copy(logs=logs.filterNot{it.id==lift.id && it.day==lift.day}+lift)
    fun withPlan(plan:Plan):Workouts{
        val result=copy(plans=(plans.filterNot{it.start==plan.start}+plan).sortedBy{it.start})
        require(logs.all{lift->result.active(lift.day)?.on(lift.day)?.any{it.id==lift.id}==true}){
            "این تاریخ با تمرین‌های ثبت‌شده تداخل دارد. تاریخ دیگری انتخاب کنید."
        }
        return result
    }
    fun json()=JSONObject().put("plans",JSONArray().apply{plans.forEach{put(it.json())}})
        .put("logs",JSONArray().apply{logs.forEach{put(JSONObject().put("day",it.day.toString())
            .put("id",it.id).put("reps",it.reps).put("kg",it.kg))}})
    companion object{
        fun read(root:JSONObject):Workouts{
            val p=root.getJSONArray("plans")
            val plans=List(p.length()){i->val o=p.getJSONObject(i);readPlan(o,LocalDate.parse(o.getString("start")))}.sortedBy{it.start}
            require(plans.distinctBy{it.start}.size==plans.size)
            val a=root.getJSONArray("logs")
            val logs=List(a.length()){i->val o=a.getJSONObject(i)
                Lift(LocalDate.parse(o.getString("day")),o.getString("id"),o.whole("reps",9999),o.getDouble("kg"))}
            require(logs.distinctBy{it.day to it.id}.size==logs.size)
            val book=Workouts(plans,logs)
            require(logs.all{l->book.active(l.day)?.on(l.day)?.any{it.id==l.id}==true})
            return book
        }
    }
}
