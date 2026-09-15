package uz.mindprotocol

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import java.util.Locale
import kotlin.math.max

class MainActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("mind_protocol", Context.MODE_PRIVATE) }
    private val repository: TaskRepository = LocalTaskRepository()
    private val audio by lazy { GameAudioManager(this) }
    private val handler = Handler(Looper.getMainLooper())

    private var lang = "ru"
    private var nickname = ""
    private var level = 0
    private var xp = 0
    private var score = 0
    private var streak = 0
    private var bestStreak = 0
    private var attempts = 0
    private var correctAnswers = 0
    private var completed = 0
    private val levelBest = mutableMapOf<Int, Int>()
    private val levelBestTime = mutableMapOf<Int, Long>()
    private val levelAttempts = mutableMapOf<Int, Int>()
    private val levelCorrectAttempts = mutableMapOf<Int, Int>()
    private val levelCorrect = mutableSetOf<Int>()
    private val unlockedAchievements = mutableSetOf<String>()
    private var currentScreen = "home"
    private var timer: CountDownTimer? = null
    private var levelStartedAt = 0L
    private var activeTaskId = -1
    private var answerLocked = false
    private var timerRemainingMillis = 0L
    private var timerDeadlineElapsed = 0L
    private var reactionStartedAt = 0L
    private var musicVolume = 0.16f
    private var sfxVolume = 0.65f
    private val saveSchema = 5

    private val bgTop = Color.rgb(4, 9, 28)
    private val bgBottom = Color.rgb(12, 8, 35)
    private val panel = Color.rgb(13, 25, 57)
    private val panel2 = Color.rgb(22, 31, 73)
    private val white = Color.WHITE
    private val muted = Color.rgb(174, 187, 220)
    private val cyan = Color.rgb(50, 206, 255)
    private val purple = Color.rgb(180, 76, 255)
    private val pink = Color.rgb(255, 67, 177)
    private val blue = Color.rgb(65, 111, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        load()
        audio.init()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (currentScreen) {
                    "home" -> finish()
                    "nickname" -> finish()
                    else -> home()
                }
            }
        })
        if (!prefs.getBoolean("age_confirmed", false)) ageGate()
        else if (nickname.isBlank()) nicknameGate()
        else home()
        startMusic()
    }

    override fun onPause() {
        if (timerDeadlineElapsed > 0L) timerRemainingMillis = (timerDeadlineElapsed - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        timer?.cancel(); timer=null
        save()
        audio.pauseMusic()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (prefs.getBoolean("music", true)) audio.resumeMusic()
        if (!answerLocked && activeTaskId > 0 && timerDeadlineElapsed > 0L) {
            val remaining=(timerDeadlineElapsed-SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            timerRemainingMillis=remaining
            repository.getTask(activeTaskId)?.let { t ->
                if(remaining<=0L){timerDeadlineElapsed=0L;if(currentScreen=="memory")memoryQuestion(t)else answer(t,false,true)}
                else if(currentScreen=="memory")startMemoryTimer(t) else if(currentScreen=="task")startTimerIfNeeded(t)
            }
        }
    }

    override fun onStop() { save(); super.onStop() }
    override fun onDestroy() { timer?.cancel(); handler.removeCallbacksAndMessages(null); audio.release(); super.onDestroy() }

    private fun tr(ru: String, en: String, uz: String) = when (lang) { "en" -> en; "uz" -> uz; else -> ru }

    private fun load() {
        lang = (prefs.getString("lang", "ru") ?: "ru").let { if (it in setOf("ru", "en", "uz")) it else "ru" }
        nickname = prefs.getString("nickname", "")?.trim()?.replace(Regex("\\s+"), " ")?.take(20) ?: ""
        level = prefs.getInt("level", 0).coerceIn(0, 100)
        xp = prefs.getInt("xp", 0).coerceAtLeast(0)
        score = prefs.getInt("score", 0).coerceAtLeast(0)
        streak = prefs.getInt("streak", 0).coerceAtLeast(0)
        bestStreak = prefs.getInt("best", 0).coerceAtLeast(0)
        attempts = prefs.getInt("attempts", 0).coerceAtLeast(0)
        correctAnswers = prefs.getInt("correct_answers", 0).coerceIn(0, attempts)
        musicVolume = (prefs.getInt("music_volume", 16) / 100f).coerceIn(0f, 1f)
        sfxVolume = (prefs.getInt("sfx_volume", 65) / 100f).coerceIn(0f, 1f)
        levelBest.clear(); levelBestTime.clear(); levelAttempts.clear(); levelCorrectAttempts.clear(); levelCorrect.clear(); unlockedAchievements.clear()
        for (id in 1..100) {
            val best = prefs.getInt("best_$id", 0); if (best > 0) levelBest[id] = best
            val tries = prefs.getInt("tries_$id", 0); if (tries > 0) levelAttempts[id] = tries
            val good = prefs.getInt("correct_tries_$id", 0); if (good > 0) levelCorrectAttempts[id] = good
            if (prefs.getBoolean("done_$id", false)) levelCorrect.add(id)
            val bt = prefs.getLong("best_time_$id", 0L); if (bt > 0) levelBestTime[id] = bt
        }
        unlockedAchievements.addAll(prefs.getStringSet("achievements", emptySet()) ?: emptySet())
        var contiguous = 0
        while (contiguous < 100 && levelCorrect.contains(contiguous + 1)) contiguous++
        level = minOf(level, contiguous)
        completed = levelCorrect.count { it <= level }
        refreshAchievements(false)
    }

    private fun save() {
        val e = prefs.edit().putInt("save_schema", saveSchema).putString("lang", lang).putString("nickname", nickname)
            .putInt("level", level).putInt("xp", xp).putInt("score", score).putInt("streak", streak).putInt("best", bestStreak)
            .putInt("attempts", attempts).putInt("correct_answers", correctAnswers).putInt("completed", completed)
            .putInt("music_volume", (musicVolume * 100).toInt()).putInt("sfx_volume", (sfxVolume * 100).toInt())
            .putStringSet("achievements", unlockedAchievements)
        levelBest.forEach { (id,v) -> e.putInt("best_$id",v) }
        levelAttempts.forEach { (id,v) -> e.putInt("tries_$id",v) }
        levelCorrectAttempts.forEach { (id,v) -> e.putInt("correct_tries_$id",v) }
        levelCorrect.forEach { e.putBoolean("done_$it",true) }
        levelBestTime.forEach { (id,v) -> e.putLong("best_time_$id",v) }
        e.apply()
    }

    private fun refreshAchievements(playSound: Boolean = true) {
        val candidates = listOf(
            "first" to (level >= 1), "chapter1" to (level >= 10), "chapter2" to (level >= 20),
            "half" to (level >= 50), "complete" to (level >= 100), "streak5" to (bestStreak >= 5),
            "streak10" to (bestStreak >= 10), "accurate50" to (correctAnswers >= 50),
            "noMistakes" to (attempts > 0 && correctAnswers == attempts)
        )
        var changed=false
        candidates.forEach { (key,on) -> if (on && unlockedAchievements.add(key)) { changed=true; if(playSound) sfx(R.raw.sfx_achievement) } }
        if(changed) save()
    }

    private fun chapterAverageTime(chapter:Int):Long? {
        val start=(chapter-1)*10+1; val values=(start..start+9).mapNotNull{levelBestTime[it]}.filter{it>0}
        return if(values.isEmpty()) null else values.average().toLong()
    }

    private fun canEnterLevel(id:Int)=id in 1..100 && (id<=level || id==level+1)

    private fun completeCurrentLevel(t:Task, correct:Boolean) {
        if(!correct)return
        levelCorrect.add(t.id)
        if(t.id==level+1) level=t.id
        completed=levelCorrect.count{it<=level}
    }

    private fun startMusic(){ audio.musicEnabled=prefs.getBoolean("music",true); audio.setMusicVolume(musicVolume); audio.startMusic() }
    private fun sfx(id:Int){ audio.sfxEnabled=prefs.getBoolean("sfx",true); audio.setSfxVolume(sfxVolume); audio.play(id) }
    private fun setMusicVolume(v:Int){ musicVolume=(v.coerceIn(0,100)/100f); audio.setMusicVolume(musicVolume); save() }
    private fun setSfxVolume(v:Int){ sfxVolume=(v.coerceIn(0,100)/100f); audio.setSfxVolume(sfxVolume); save() }

    private fun ageGate(){
        AlertDialog.Builder(this).setTitle(tr("Возрастное ограничение 16+","Age restriction 16+","Yosh cheklovi 16+"))
            .setMessage(tr("Эта игра рассчитана на пользователей 16 лет и старше.","This game is intended for users aged 16 and older.","Bu o‘yin 16 yosh va undan kattalar uchun mo‘ljallangan."))
            .setNegativeButton(tr("Выйти","Exit","Chiqish")){_,_->finish()}
            .setPositiveButton(tr("Мне 16+","I am 16+","Men 16+man")){_,_->prefs.edit().putBoolean("age_confirmed",true).apply(); if(nickname.isBlank()) nicknameGate() else home()}.setCancelable(false).show()
    }

    private fun nicknameGate(){
        val input=EditText(this).apply{hint=tr("Введите ник","Enter your nickname","Nikni kiriting");setText(nickname);setSingleLine();inputType=InputType.TYPE_CLASS_TEXT;setTextColor(white)}
        val box=base(); box.addView(label("MIND PROTOCOL",30f,true)); box.addView(label(tr("Создай локальный профиль","Create a local profile","Lokal profil yarating"),15f,false,muted)); box.addView(input)
        box.addView(button(tr("Продолжить","Continue","Davom etish"),true).also{b->b.setOnClickListener{val v=input.text.toString().trim().replace(Regex("\\s+")," ");if(v.length<2){input.error=tr("Минимум 2 символа","At least 2 characters","Kamida 2 ta belgi");return@setOnClickListener};nickname=v.take(20);save();home()}})
        show(box,"nickname")
    }

    private fun base(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(28))
        val bg = BitmapDrawable(resources, BitmapFactory.decodeResource(resources, R.drawable.night_mountains)).apply {
            gravity = Gravity.FILL
            alpha = 205
        }
        setBackground(bg)
    }

    private fun dp(v:Int)= (v*resources.displayMetrics.density).toInt()
    private fun neonBackground()=android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(3,8,28),Color.rgb(7,12,38),Color.rgb(17,7,36))).apply { alpha=235 }
    private fun glowBackground(top:Int=Color.argb(92,28,42,88),bottom:Int=Color.argb(58,19,12,54),stroke:Int=Color.argb(170,90,125,255))=android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,intArrayOf(top,bottom)).apply{cornerRadius=dp(22).toFloat();setStroke(dp(1),stroke)}
    private fun label(text:String,size:Float=16f,bold:Boolean=false,color:Int=white)=TextView(this).apply{this.text=text;textSize=size;setTextColor(color);gravity=Gravity.CENTER_VERTICAL;setPadding(dp(2),dp(4),dp(2),dp(4));if(bold)setTypeface(Typeface.DEFAULT,Typeface.BOLD)}

    private fun card(content:View, accentLine:Boolean=true)=LinearLayout(this).apply{
        orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(12),dp(16),dp(12));background=glowBackground();addView(content)
        layoutParams=LinearLayout.LayoutParams(-1,-2).apply{setMargins(0,dp(6),0,dp(6))}
    }

    private fun button(title:String,primary:Boolean=false)=MaterialButton(this).apply{
        text=title;textSize=15f;isAllCaps=false;setTextColor(white);cornerRadius=dp(18);minHeight=dp(52);insetTop=dp(2);insetBottom=dp(2)
        background=glowBackground(if(primary)Color.argb(145,24,126,236) else Color.argb(82,30,45,96),if(primary)Color.argb(105,129,37,216) else Color.argb(48,18,18,64),if(primary)Color.argb(230,82,210,255) else Color.argb(130,92,116,220))
        layoutParams=LinearLayout.LayoutParams(-1,-2).apply{setMargins(0,dp(4),0,dp(4))}
    }

    private fun show(root:View,screen:String){
        currentScreen=screen
        val scroll=ScrollView(this).apply{setFillViewport(true);setBackground(neonBackground())}
        scroll.addView(root,android.view.ViewGroup.LayoutParams(-1,-1))
        setContentView(scroll)
    }
    private fun header(title:String,subtitle:String?=null):LinearLayout{val h=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL};h.addView(button("‹",false).apply{layoutParams=LinearLayout.LayoutParams(dp(52),dp(52));setOnClickListener{home()}});val mid=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;addView(label(title,22f,true));if(subtitle!=null)addView(label(subtitle,12f,false,muted))};h.addView(mid,LinearLayout.LayoutParams(0,-2,1f));h.addView(label("♥ $streak",15f,true,pink).apply{gravity=Gravity.CENTER;setBackground(glowBackground(Color.rgb(35,19,67),Color.rgb(24,14,49),pink));setPadding(dp(12),dp(8),dp(12),dp(8))});return h}

    private fun bottomNav(parent:LinearLayout, selected:String){
        val bar=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER;setPadding(dp(4),dp(8),dp(4),0)}
        data class Nav(val key:String,val icon:String,val ru:String,val en:String,val uz:String,val action:()->Unit)
        listOf(
            Nav("home","⌂","Главная","Home","Bosh sahifa",::home),
            Nav("games","◆","Игры","Games","O‘yinlar",::miniGames),
            Nav("chapters","▦","Главы","Chapters","Boblar",::chapters),
            Nav("stats","◈","Статистика","Stats","Statistika",::stats),
            Nav("settings","⚙","Настройки","Settings","Sozlamalar",::settings)
        ).forEach{n->
            val b=TextView(this).apply{
                text="${n.icon}\n${tr(n.ru,n.en,n.uz)}";textSize=11f;gravity=Gravity.CENTER;setTextColor(if(n.key==selected)cyan else muted);setPadding(dp(4),dp(6),dp(4),dp(6));
                layoutParams=LinearLayout.LayoutParams(0,dp(58),1f);setOnClickListener{n.action()}
            };bar.addView(b)
        }
        parent.addView(bar)
    }

    private fun home(){
        cancelActiveTimer();activeTaskId=-1;answerLocked=false
        val r=base()
        r.addView(label("MIND PROTOCOL",31f,true).apply{gravity=Gravity.CENTER})
        r.addView(label(tr("Интеллектуальная кампания • 16+","Intellectual campaign • 16+","Intellektual kampaniya • 16+"),14f,false,muted).apply{gravity=Gravity.CENTER})
        r.addView(card(LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;addView(label("◉",42f,true,purple),LinearLayout.LayoutParams(dp(72),dp(72)));val info=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.VERTICAL;addView(label(nickname,20f,true));addView(label(tr("Локальный профиль","Local profile","Lokal profil"),13f,false,muted))};addView(info,LinearLayout.LayoutParams(0,-2,1f));addView(label("›",36f,true))}))
        val stats=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;addView(label("${tr("Уровень","Level","Daraja")} $level / 100",21f,true));addView(ProgressBar(this@MainActivity,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;progress=level;progressDrawable=android.graphics.drawable.ClipDrawable(glowBackground(cyan,purple,cyan),Gravity.LEFT,1)});val row=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER};addView(label("⭐\n$xp XP",16f,true),LinearLayout.LayoutParams(0,dp(58),1f));addView(label("🏆\n$score",16f,true),LinearLayout.LayoutParams(0,dp(58),1f));addView(label("🔥\n$streak",16f,true),LinearLayout.LayoutParams(0,dp(58),1f))};r.addView(card(stats))
        r.addView(button(if(level<100)"▶  ${tr("Продолжить","Continue","Davom etish")}" else "✓  ${tr("Кампания завершена","Campaign complete","Kampaniya tugadi")}",true).also{b->b.setOnClickListener{if(level<100)repository.getTask(level+1)?.let{task(it)}else stats()}})
        val grid=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        data class HomeItem(val icon:String,val ru:String,val en:String,val uz:String,val action:()->Unit)
        listOf(
            HomeItem("🎮","Мини-игры","Mini-games","Mini-o‘yinlar",::miniGames),
            HomeItem("▦","Главы","Chapters","Boblar",::chapters),
            HomeItem("▥","Статистика","Statistics","Statistika",::stats),
            HomeItem("🏅","Достижения","Achievements","Yutuqlar",::achievements),
            HomeItem("⚙","Настройки","Settings","Sozlamalar",::settings)
        ).forEach{item->grid.addView(button("${item.icon}  ${tr(item.ru,item.en,item.uz)}   ›").also{b->b.setOnClickListener{item.action()}})}
        r.addView(grid)
        r.addView(label("\n“${tr("Каждый день — новая версия тебя.","Every day — a new version of you.","Har kun — o‘zingizning yangi versiyangiz.")}”\n\nMIND PROTOCOL\nTHINK • LEARN • GROW",14f,false,muted).apply{gravity=Gravity.CENTER})
        bottomNav(r,"home")
        show(r,"home")
    }

    private fun chapters(){
        val r=base();r.addView(header(tr("Главы","Chapters","Boblar"),"10 × 10"));r.addView(label(tr("Проходи главы последовательно. Следующий уровень открывается после успешного ответа.","Complete chapters in order. The next level unlocks after a successful answer.","Boblarni ketma-ket bajaring. Keyingi daraja to‘g‘ri javobdan so‘ng ochiladi."),14f,false,muted))
        val names=listOf(tr("Внимание","Attention","Diqqat"),tr("Память","Memory","Xotira"),tr("Логика","Logic","Mantiq"),tr("Закономерности","Patterns","Qonuniyatlar"),tr("Шифры","Ciphers","Shifrlar"),tr("Анализ","Analysis","Tahlil"),tr("Решения","Decisions","Qarorlar"),tr("Пространство","Spatial","Fazoviy"),tr("Комбо","Combo","Kombo"),tr("Финал","Final","Final"))
        for(ch in 1..10){val start=(ch-1)*10+1;val unlocked=ch==1||level>=start-1;val done=(start..start+9).count{levelCorrect.contains(it)};val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;addView(label("${if(unlocked)"◉" else "🔒"}  ${ch}. ${names[ch-1]}   $done/10",18f,true));val row=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL};for(i in 0 until 5){val id=start+i;row.addView(button(if(levelCorrect.contains(id))"✓ $id" else if(canEnterLevel(id))"$id" else "🔒").apply{layoutParams=LinearLayout.LayoutParams(0,dp(50),1f).also{it.setMargins(dp(2),dp(2),dp(2),dp(2))};setOnClickListener{if(canEnterLevel(id))repository.getTask(id)?.let{task(it)}}})};addView(row);val row2=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL};for(i in 5 until 10){val id=start+i;row2.addView(button(if(levelCorrect.contains(id))"✓ $id" else if(canEnterLevel(id))"$id" else "🔒").apply{layoutParams=LinearLayout.LayoutParams(0,dp(50),1f).also{it.setMargins(dp(2),dp(2),dp(2),dp(2))};setOnClickListener{if(canEnterLevel(id))repository.getTask(id)?.let{task(it)}}})};addView(row2)};r.addView(card(box))}
        r.addView(button("← ${tr("Назад","Back","Orqaga")}").also{it.setOnClickListener{home()}});show(r,"chapters")
    }

    private fun task(t:Task){
        cancelActiveTimer();activeTaskId=t.id;answerLocked=false;if(!canEnterLevel(t.id)){home();return};if(t.type=="memory"&&memoryText(t)!=null){memory(t);return}
        val r=base();r.addView(header("${tr("Уровень","Level","Daraja")} ${t.id} / 100",type(t.type)));r.addView(label("▰▰▰▱▱▱",12f,false,purple).apply{gravity=Gravity.CENTER});r.addView(card(LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER
            if(t.type=="attention"||t.type=="combined"||t.type=="final"){
                addView(android.widget.ImageView(this@MainActivity).apply{
                    setImageResource(R.drawable.neon_brain)
                    adjustViewBounds=true
                    scaleType=android.widget.ImageView.ScaleType.CENTER_INSIDE
                    layoutParams=LinearLayout.LayoutParams(-1,dp(180))
                })
            } else addView(label(iconFor(t.type),54f,true,purple).apply{gravity=Gravity.CENTER})
            addView(label(when(lang){"en"->t.en;"uz"->t.uz;else->t.ru},23f,true).apply{gravity=Gravity.CENTER})
        }));if(t.seconds>0)r.addView(label("⏱ ${t.seconds}s",18f,true,cyan).apply{gravity=Gravity.CENTER});val options=when(lang){"en"->t.enOptions;"uz"->t.uzOptions;else->t.ruOptions};options.forEachIndexed{i,opt->r.addView(button("${i+1}     $opt",false).also{b->b.setOnClickListener{sfx(R.raw.sfx_select);answer(t,i==t.correct)}})};r.addView(button("← ${tr("Меню","Menu","Menyu")}").also{it.setOnClickListener{home()}});show(r,"task");levelStartedAt=System.currentTimeMillis();timerRemainingMillis=t.seconds*1000L;startTimerIfNeeded(t)
    }

    private fun iconFor(type:String)=when(type){"attention"->"🧠";"memory"->"▦";"logic"->"Σ";"pattern"->"◈";"cipher"->"⌘";"analysis"->"◉";"decision"->"⚡";"spatial"->"◇";"combined"->"✦";else->"♛"}
    private fun type(s:String)=when(s){"attention"->tr("Внимание","Attention","Diqqat");"memory"->tr("Память","Memory","Xotira");"logic"->tr("Логика","Logic","Mantiq");"pattern"->tr("Закономерности","Patterns","Qonuniyatlar");"cipher"->tr("Шифры","Ciphers","Shifrlar");"analysis"->tr("Анализ","Analysis","Tahlil");"decision"->tr("Решения","Decisions","Qarorlar");"spatial"->tr("Пространство","Spatial","Fazoviy");"combined"->tr("Комбо","Combo","Kombo");else->tr("Финал","Final","Final")}

    private fun startTimerIfNeeded(t:Task){if(t.seconds<=0||answerLocked||activeTaskId!=t.id)return;val duration=if(timerRemainingMillis>0)timerRemainingMillis else t.seconds*1000L;timer?.cancel();timerRemainingMillis=duration;timerDeadlineElapsed=SystemClock.elapsedRealtime()+duration;timer=object:CountDownTimer(duration,250){override fun onTick(ms:Long){timerRemainingMillis=ms};override fun onFinish(){timerRemainingMillis=0;timerDeadlineElapsed=0;answer(t,false,true)}}.start()}
    private fun cancelActiveTimer(){timer?.cancel();timer=null;timerRemainingMillis=0;timerDeadlineElapsed=0}

    private fun memoryText(t:Task)=when(lang){"en"->t.memoryEn?:t.memoryRu;"uz"->t.memoryUz?:t.memoryRu;else->t.memoryRu}
    private fun memory(t:Task){val r=base();r.addView(header(tr("Запомни","Memorize","Eslab qol")));r.addView(card(LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;addView(label("▦",50f,true,cyan).apply{gravity=Gravity.CENTER});addView(label(memoryText(t)?:"",30f,true).apply{gravity=Gravity.CENTER});addView(label("⏱ 5s",16f,true,muted).apply{gravity=Gravity.CENTER})}));show(r,"memory");if(timerRemainingMillis<=0)timerRemainingMillis=5000;startMemoryTimer(t)}
    private fun startMemoryTimer(t:Task){if(answerLocked||activeTaskId!=t.id||currentScreen!="memory")return;val d=timerRemainingMillis.coerceIn(1,5000);timer?.cancel();timerDeadlineElapsed=SystemClock.elapsedRealtime()+d;timer=object:CountDownTimer(d,250){override fun onTick(ms:Long){timerRemainingMillis=ms};override fun onFinish(){timerRemainingMillis=0;timerDeadlineElapsed=0;memoryQuestion(t)}}.start()}
    private fun memoryQuestion(t:Task){val r=base();r.addView(header("${tr("Уровень","Level","Daraja")} ${t.id}"));r.addView(card(label(when(lang){"en"->t.en;"uz"->t.uz;else->t.ru},22f,true)));val ops=when(lang){"en"->t.enOptions;"uz"->t.uzOptions;else->t.ruOptions};ops.forEachIndexed{i,o->r.addView(button("${i+1}     $o").also{it.setOnClickListener{answer(t,i==t.correct)}})};show(r,"task");levelStartedAt=System.currentTimeMillis()}

    private fun answer(t:Task,correct:Boolean,timedOut:Boolean=false){if(answerLocked||activeTaskId!=t.id)return;answerLocked=true;cancelActiveTimer();attempts++;if(correct)sfx(R.raw.sfx_success)else sfx(if(timedOut)R.raw.sfx_timeout else R.raw.sfx_fail);val elapsed=if(levelStartedAt>0)(System.currentTimeMillis()-levelStartedAt).coerceAtLeast(0)else 0;val first=correct&&!levelCorrect.contains(t.id);val gain=if(first)100+(streak+1)*10 else 0;if(correct){correctAnswers++;if(first){streak++;bestStreak=max(bestStreak,streak);xp+=100;score+=gain}}else streak=0;levelAttempts[t.id]=(levelAttempts[t.id]?:0)+1;if(correct){levelCorrectAttempts[t.id]=(levelCorrectAttempts[t.id]?:0)+1;levelCorrect.add(t.id);if(first)levelBest[t.id]=max(levelBest[t.id]?:0,gain);if(elapsed>0)levelBestTime[t.id]=minOf(levelBestTime[t.id]?:Long.MAX_VALUE,elapsed)};completeCurrentLevel(t,correct);refreshAchievements();save();result(t,correct,timedOut,gain,elapsed)}

    private fun result(t:Task,correct:Boolean,timedOut:Boolean,gain:Int,elapsed:Long){val r=base();r.addView(header(if(correct)tr("Отлично!","Excellent!","Ajoyib!") else tr("Попробуй ещё","Try again","Yana urinib ko‘ring")));r.addView(label(if(correct)"✓" else "✕",58f,true,if(correct)cyan else pink).apply{gravity=Gravity.CENTER});r.addView(label(if(correct)"+$gain ${tr("XP / очки","XP / points","XP / ochko")}" else if(timedOut)tr("Время вышло","Time is up","Vaqt tugadi") else tr("Ответ неверный","Incorrect answer","Javob noto‘g‘ri"),20f,true).apply{gravity=Gravity.CENTER});val ex=ExplanationBank.get(t.id,lang);r.addView(card(LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;addView(label("💡 ${tr("Разбор","Explanation","Izoh")}",18f,true));addView(label(ex,15f,false,muted))}));r.addView(label("${tr("Лучшее время","Best time","Eng yaxshi vaqt")}: ${if(levelBestTime[t.id]!=null)"${levelBestTime[t.id]!!/1000.0}s" else "—"}",14f,false,muted).apply{gravity=Gravity.CENTER});if(correct&&level<100){if(t.id%10==0){sfx(R.raw.sfx_chapter_complete);sfx(R.raw.sfx_unlock);r.addView(label(tr("Глава завершена — следующая открыта!","Chapter complete — next chapter unlocked!","Bob tugadi — keyingi bob ochildi!"),17f,true).apply{gravity=Gravity.CENTER});r.addView(button(tr("Открыть главы","Open chapters","Boblarni ochish"),true).also{it.setOnClickListener{chapters()}})}else r.addView(button(tr("Следующий уровень →","Next level →","Keyingi daraja →"),true).also{it.setOnClickListener{repository.getTask(level+1)?.let{task(it)}}})}else if(level>=100)r.addView(button(tr("Финальные результаты","Final results","Yakuniy natijalar"),true).also{it.setOnClickListener{stats()}})else r.addView(button(tr("Повторить","Retry","Qayta urinish"),true).also{it.setOnClickListener{task(t)}});r.addView(button(tr("Главное меню","Home","Bosh menyu")).also{it.setOnClickListener{home()}});show(r,"result")}

    private fun miniGames(){
        val r=base()
        r.addView(header(tr("Мини-игры","Mini-games","Mini-o‘yinlar"),tr("Короткие интеллектуальные испытания","Short brain challenges","Qisqa aqliy sinovlar")))
        data class MiniItem(val icon:String,val ru:String,val en:String,val uz:String,val dr:String,val de:String,val du:String)
        val games=listOf(
            MiniItem("◉","Фокус","Focus","Diqqat","Найди цель среди похожих символов","Find the target among similar symbols","O‘xshash belgilar orasidan maqsadni toping"),
            MiniItem("▦","Память","Memory","Xotira","Запомни и восстанови последовательность клеток","Memorize and restore a tile sequence","Kataklar ketma-ketligini eslab tiklang"),
            MiniItem("◇","Отличие","Odd One","Farq","Найди единственную изменённую клетку","Find the single changed tile","Yagona o‘zgargan katakni toping"),
            MiniItem("⚡","Реакция","Reaction","Reaksiya","Точно поймай момент сигнала","Catch the signal precisely","Signalni aniq tuting"),
            MiniItem("Σ","Цепочка","Chain","Zanjir","Определи правило и продолжи цепочку","Infer the rule and continue the chain","Qoidani topib zanjirni davom ettiring"),
            MiniItem("✦","Поворот","Rotation","Burish","Мысленно поверни фигуру и выбери результат","Rotate the shape mentally and choose the result","Shaklni xayolan burib natijani tanlang")
        )
        games.forEachIndexed{index,g->
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            row.addView(label(g.icon,34f,true,if(index%2==0)cyan else purple),LinearLayout.LayoutParams(dp(58),dp(64)))
            val info=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;addView(label(tr(g.ru,g.en,g.uz),18f,true));addView(label(tr(g.dr,g.de,g.du),12f,false,muted))}
            row.addView(info,LinearLayout.LayoutParams(0,-2,1f));row.addView(label("›",30f,true,cyan))
            row.setOnClickListener{when(index){0->focusGame();1->memoryGame();2->oddOne();3->reaction();4->numberChain();5->rotateGame()}}
            r.addView(card(row))
        }
        bottomNav(r,"games")
        show(r,"miniGames")
    }

    private fun miniBack(r:LinearLayout){ bottomNav(r,"games") }

    private fun focusGame(){
        val r=base();r.addView(header(tr("Фокус","Focus","Diqqat"),tr("Раунд 1 из 5","Round 1 of 5","5 raunddan 1")))
        val target=listOf("◆","●","■","▲").random();r.addView(card(label(tr("Цель: $target","Target: $target","Maqsad: $target"),24f,true,cyan).apply{gravity=Gravity.CENTER}))
        val grid=android.widget.GridLayout(this).apply{columnCount=4;rowCount=4};val pos=(0 until 16).random();
        for(i in 0 until 16){val symbol=if(i==pos)target else listOf("◆","●","■","▲").filter{it!=target}.random();grid.addView(button(symbol).apply{layoutParams=android.widget.GridLayout.LayoutParams().apply{width=dp(70);height=dp(62);setMargins(dp(3),dp(3),dp(3),dp(3))};setOnClickListener{if(i==pos)bumpResult(tr("Фокус пройден","Focus cleared","Diqqat muvaffaqiyatli"),tr("Цель найдена без ошибки.","Target found without a mistake.","Maqsad xatosiz topildi."))else{sfx(R.raw.sfx_fail)}}})}
        r.addView(grid);miniBack(r);show(r,"miniFocus")
    }

    private fun memoryGame(){
        val r=base();r.addView(header(tr("Память","Memory","Xotira"),tr("Раунд 1 из 5","Round 1 of 5","5 raunddan 1")));r.addView(label(tr("Запомни порядок подсветки.","Memorize the highlight order.","Yoritilish tartibini eslab qoling."),16f,true).apply{gravity=Gravity.CENTER})
        val grid=android.widget.GridLayout(this).apply{columnCount=4;rowCount=4};val cells=Array(16){button("")};cells.forEachIndexed{i,b->b.layoutParams=android.widget.GridLayout.LayoutParams().apply{width=dp(68);height=dp(62);setMargins(dp(3),dp(3),dp(3),dp(3))};grid.addView(b)};r.addView(grid);show(r,"miniMemory")
        val seq=(0 until 16).shuffled().take(6);seq.forEach{cells[it].text="●";cells[it].setTextColor(cyan)}
        handler.postDelayed({if(currentScreen!="miniMemory")return@postDelayed;cells.forEach{it.text="";it.setTextColor(white)};r.addView(label(tr("Повтори последовательность","Repeat the sequence","Ketma-ketlikni takrorlang"),17f,true,cyan).apply{gravity=Gravity.CENTER});var p=0;cells.forEachIndexed{i,b->b.setOnClickListener{if(i==seq[p]){b.text="●";b.setTextColor(cyan);p++;if(p==seq.size)bumpResult(tr("Память пройдена","Memory cleared","Xotira muvaffaqiyatli"),tr("Последовательность восстановлена.","Sequence restored.","Ketma-ketlik tiklandi."))}else{p=0;sfx(R.raw.sfx_fail);cells.forEach{it.text=""}}}};miniBack(r)},2200)
    }

    private fun oddOne(){
        val r=base();r.addView(header(tr("Найди отличие","Odd One","Farq"),tr("Одна клетка отличается по оттенку","One tile differs in shade","Bitta katak tus bilan farq qiladi")))
        val grid=android.widget.GridLayout(this).apply{columnCount=4;rowCount=4};val odd=(0 until 16).random();for(i in 0 until 16){grid.addView(button(if(i==odd)"◈" else "◆").apply{layoutParams=android.widget.GridLayout.LayoutParams().apply{width=dp(70);height=dp(62);setMargins(dp(3),dp(3),dp(3),dp(3))};setOnClickListener{if(i==odd)bumpResult(tr("Найдено","Found","Topildi"),tr("Изменённая клетка определена.","The changed tile was identified.","O‘zgargan katak aniqlandi."))else{sfx(R.raw.sfx_fail)}}})};r.addView(grid);miniBack(r);show(r,"miniOdd")
    }

    private fun reaction(){
        val r=base();r.addView(header(tr("Реакция","Reaction","Reaksiya")));r.addView(label(tr("Жди сигнала. Раннее нажатие — ошибка.","Wait for the signal. Early tap is a mistake.","Signalni kuting. Erta bosish xato."),17f,true).apply{gravity=Gravity.CENTER});val b=button(tr("Жди…","Wait…","Kuting…"),false);r.addView(b);val stat=label(tr("Раунд 1 / 3","Round 1 / 3","1 / 3 raund"),14f,false,muted).apply{gravity=Gravity.CENTER};r.addView(stat);show(r,"miniReaction");reactionStartedAt=0L;val delay=(1000..2600).random().toLong();handler.postDelayed({if(currentScreen=="miniReaction"){reactionStartedAt=SystemClock.elapsedRealtime();b.text=tr("НАЖМИ!","TAP!","BOSING!");b.setOnClickListener{val ms=SystemClock.elapsedRealtime()-reactionStartedAt;sfx(R.raw.sfx_success);b.text="${ms} ms";stat.text=tr("Результат сохранён","Result recorded","Natija saqlandi")}}},delay);b.setOnClickListener{if(reactionStartedAt==0L){handler.removeCallbacksAndMessages(null);sfx(R.raw.sfx_fail);b.text=tr("Слишком рано","Too early","Juda erta")}}}

    private fun numberChain(){
        val r=base();r.addView(header(tr("Числовая цепочка","Number chain","Sonlar zanjiri")));val puzzles=listOf(listOf(3,6,12,24) to 48,listOf(2,5,10,17) to 26,listOf(81,27,9,3) to 1,listOf(4,9,16,25) to 36);val chosen=puzzles.random();val seq=chosen.first;val ans=chosen.second;r.addView(card(label(seq.joinToString("   ")+"   ?",27f,true).apply{gravity=Gravity.CENTER}));r.addView(label(tr("Найди правило.","Find the rule.","Qoidani toping."),16f,true).apply{gravity=Gravity.CENTER});val opts=(listOf(ans,ans+3,ans+6,ans-3)).shuffled();opts.forEach{v->r.addView(button(v.toString()).also{b->b.setOnClickListener{if(v==ans)bumpResult(tr("Цепочка решена","Chain solved","Zanjir yechildi"),tr("Все переходы следуют одному правилу.","Every transition follows one rule.","Barcha o‘tishlar bitta qoidaga bo‘ysunadi."))else sfx(R.raw.sfx_fail)}})};miniBack(r);show(r,"miniNumber")
    }

    private fun rotateGame(){
        val r=base();r.addView(header(tr("Поворот","Rotation","Burish")));r.addView(label(tr("Поверни фигуру на 90° по часовой стрелке.","Rotate the shape 90° clockwise.","Shaklni soat yo‘nalishida 90° ga buring."),17f,true).apply{gravity=Gravity.CENTER});r.addView(card(label("▲\n◀ ● ▶\n▼",34f,true,cyan).apply{gravity=Gravity.CENTER}));val opts=listOf("◀","▲","▶","▼");opts.forEachIndexed{i,v->r.addView(button(v).also{b->b.setOnClickListener{if(v=="▼")bumpResult(tr("Поворот верный","Rotation correct","Burilish to‘g‘ri"),tr("После поворота фигура занимает указанный ориентир.","The rotated figure matches the required orientation.","Burilgan shakl kerakli yo‘nalishga mos."))else sfx(R.raw.sfx_fail)}})};miniBack(r);show(r,"miniRotate")
    }

    private fun bumpResult(title:String,message:String){sfx(R.raw.sfx_success);AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK"){_,_->miniGames()}.show()}

    private fun profile(){val r=base();r.addView(header(tr("Профиль","Profile","Profil")));r.addView(card(LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;addView(label("◉",52f,true,purple),LinearLayout.LayoutParams(dp(76),dp(76)));val info=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.VERTICAL;addView(label(nickname,21f,true));addView(label(tr("Локальный профиль","Local profile","Lokal profil"),13f,false,muted))};addView(info,LinearLayout.LayoutParams(0,-2,1f))}));r.addView(label("👑  ${tr("Уровень игрока","Player level","O‘yinchi darajasi")}: ${(xp/500)+1}",17f,true));r.addView(label("⭐ $xp XP     🏆 $score     🔥 $bestStreak",17f,true));r.addView(button("✎  ${tr("Изменить ник","Change nickname","Nikni o‘zgartirish")}").also{it.setOnClickListener{editNickname{profile()}}});r.addView(button("⚙  ${tr("Настройки","Settings","Sozlamalar")}").also{it.setOnClickListener{settings()}});r.addView(button("← ${tr("Назад","Back","Orqaga")}").also{it.setOnClickListener{home()}});show(r,"profile")}
    private fun editNickname(after:()->Unit){val input=EditText(this).apply{setText(nickname);setSingleLine();setTextColor(white);inputType=InputType.TYPE_CLASS_TEXT};AlertDialog.Builder(this).setTitle(tr("Изменить ник","Change nickname","Nikni o‘zgartirish")).setView(input).setNegativeButton(tr("Отмена","Cancel","Bekor qilish"),null).setPositiveButton(tr("Сохранить","Save","Saqlash")){_,_->val v=input.text.toString().trim();if(v.length>=2){nickname=v.take(20);save();after()}}.show()}

    private fun stats(){
        val r=base()
        r.addView(header(tr("Статистика","Statistics","Statistika"),tr("Твоя динамика","Your progress","Sizning progressingiz")))
        val acc=if(attempts==0)0 else correctAnswers*100/attempts
        val metrics=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        metrics.addView(label("⭐\n$xp\nXP",15f,true).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(0,dp(76),1f))
        metrics.addView(label("🎯\n$completed\n${tr("игр","games","o‘yin")}",15f,true).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(0,dp(76),1f))
        metrics.addView(label("🏆\n$acc%\n${tr("точность","accuracy","aniqlik")}",15f,true).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(0,dp(76),1f))
        r.addView(card(metrics))
        r.addView(label(tr("Прогресс по главам","Chapter progress","Boblar bo‘yicha progress"),19f,true))
        for(ch in 1..10){
            val start=(ch-1)*10+1
            val done=(start..start+9).count{levelCorrect.contains(it)}
            r.addView(label("${ch.toString().padStart(2,'0')}   ${"█".repeat(done)}${"░".repeat(10-done)}   $done/10",14f,false,muted))
        }
        r.addView(label("${tr("Попытки","Attempts","Urinishlar")}: $attempts\n${tr("Правильные ответы","Correct answers","To‘g‘ri javoblar")}: $correctAnswers\n${tr("Лучшая серия","Best streak","Eng yaxshi seriya")}: $bestStreak",16f,true))
        r.addView(button("← ${tr("Назад","Back","Orqaga")}").also{it.setOnClickListener{home()}})
        show(r,"stats")
    }

    private fun achievements(){val r=base();r.addView(header(tr("Достижения","Achievements","Yutuqlar")));val items=listOf("first" to tr("Первый шаг — 1 уровень","First step — level 1","Birinchi qadam — 1-daraja"),"chapter1" to tr("Фокус — глава 1","Focus — chapter 1","Fokus — 1-bob"),"chapter2" to tr("Память — глава 2","Memory — chapter 2","Xotira — 2-bob"),"half" to tr("Аналитик — 50 уровней","Analyst — 50 levels","Tahlilchi — 50 daraja"),"complete" to tr("Исследователь — 100 уровней","Researcher — 100 levels","Tadqiqotchi — 100 daraja"),"streak5" to tr("Серия ×5","5 streak","5-seriya"),"streak10" to tr("Серия ×10","10 streak","10-seriya"),"accurate50" to tr("Точный ум — 50 правильных","Accurate mind — 50 correct","Aniq aql — 50 to‘g‘ri"));items.forEach{(k,v)->r.addView(card(label("${if(unlockedAchievements.contains(k))"✓" else "🔒"}  $v",16f,true)))};r.addView(button("← ${tr("Назад","Back","Orqaga")}").also{it.setOnClickListener{home()}});show(r,"achievements")}

    private fun settings(){val r=base();r.addView(header(tr("Настройки","Settings","Sozlamalar")));r.addView(label("⚙  ${tr("Персонализация","Personalization","Shaxsiylashtirish")}",18f,true));r.addView(button("🌐  ${tr("Язык","Language","Til")}: ${when(lang){"en"->"English";"uz"->"O‘zbekcha";else->"Русский"}} ").also{it.setOnClickListener{lang=when(lang){"ru"->"en";"en"->"uz";else->"ru"};save();settings()}});r.addView(button("♫  ${tr("Музыка","Music","Musiqa")}: ${if(prefs.getBoolean("music",true))tr("вкл.","on","yoq.")else tr("выкл.","off","o‘ch.")}").also{it.setOnClickListener{val on=!prefs.getBoolean("music",true);prefs.edit().putBoolean("music",on).apply();audio.musicEnabled=on;if(on)audio.startMusic()else audio.pauseMusic();settings()}});r.addView(label("${tr("Громкость музыки","Music volume","Musiqa ovozi")}: ${(musicVolume*100).toInt()}%",13f,false,muted));r.addView(SeekBar(this).apply{max=100;progress=(musicVolume*100).toInt();setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onProgressChanged(s:SeekBar?,v:Int,from:Boolean){if(from)setMusicVolume(v)};override fun onStartTrackingTouch(s:SeekBar?){ };override fun onStopTrackingTouch(s:SeekBar?){}})});r.addView(button("🔊  ${tr("Звуковые эффекты","Sound effects","Ovozli effektlar")}: ${if(prefs.getBoolean("sfx",true))tr("вкл.","on","yoq.")else tr("выкл.","off","o‘ch.")}").also{it.setOnClickListener{prefs.edit().putBoolean("sfx",!prefs.getBoolean("sfx",true)).apply();settings()}});r.addView(label(tr("Приложение полностью офлайн. Все результаты и настройки хранятся локально.","The app is fully offline. Results and settings are stored locally.","Ilova to‘liq oflayn. Natijalar va sozlamalar lokal saqlanadi."),14f,false,muted));r.addView(button("↻  ${tr("Сбросить прогресс","Reset progress","Progressni tiklash")}").also{b->b.setOnClickListener{AlertDialog.Builder(this).setTitle(tr("Сбросить прогресс?","Reset progress?","Progress tiklansinmi?" )).setMessage(tr("Ник, язык и настройки останутся.","Nickname, language and settings will remain.","Nik, til va sozlamalar saqlanadi.")).setNegativeButton(tr("Отмена","Cancel","Bekor qilish"),null).setPositiveButton(tr("Сбросить","Reset","Tiklash")){_,_->resetProgress()}.show()}});r.addView(button("← ${tr("Назад","Back","Orqaga")}").also{it.setOnClickListener{home()}});show(r,"settings")}

    private fun resetProgress(){val age=prefs.getBoolean("age_confirmed",false);val nick=nickname;val language=lang;val music=prefs.getBoolean("music",true);val sfxOn=prefs.getBoolean("sfx",true);val mv=prefs.getInt("music_volume",16);val sv=prefs.getInt("sfx_volume",65);prefs.edit().clear().putBoolean("age_confirmed",age).putString("nickname",nick).putString("lang",language).putBoolean("music",music).putBoolean("sfx",sfxOn).putInt("music_volume",mv).putInt("sfx_volume",sv).apply();load();home()}
}
