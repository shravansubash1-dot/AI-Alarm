package com.aialarm.proto

/**
 * The pre-written line library. These are voiced ONCE per user (name + voice) and reused every
 * morning, which is what keeps the running cost near zero. {name} is replaced with the user's name.
 *
 * Gender-neutral wording on purpose: Hindi/Tamil verbs change with the speaker's and listener's
 * gender, and the app doesn't know either.
 */
enum class Cat { GREETING, BACK, SNOOZE_OK_1, SNOOZE_OK_2, REFUSE, ESCALATE, SING, AWAKE_CHECK, WRONG_DAY, AWAKE_ACK, EXCUSE }

object Lines {

    fun get(mode: LangMode, cat: Cat): List<String> = when (mode) {
        LangMode.TANGLISH -> tanglish[cat]
        LangMode.HINGLISH -> hinglish[cat]
        LangMode.ENGLISH -> english[cat]
    } ?: emptyList()

    /** English lines are also the offline fallback, read by the phone's built-in voice. */
    fun offline(cat: Cat): List<String> = english[cat] ?: emptyList()

    private val tanglish: Map<Cat, List<String>> = mapOf(
        Cat.GREETING to listOf(
            "Good morning {name}! எழுந்திரு, time ஆச்சு!",
            "{name}, rise and shine! இன்னைக்கு ஒரு புது நாள், எழுந்திரு பார்ப்போம்.",
            "Hello {name}! அலாரம் அடிக்கல, நான் தான் பேசுறேன். Wake up!",
        ),
        Cat.BACK to listOf(
            "Five minutes முடிஞ்சுது {name}! நான் திரும்ப வந்துட்டேன்.",
            "Time up {name}! இப்போ எழுந்திரு.",
        ),
        Cat.SNOOZE_OK_1 to listOf(
            "சரி சரி, five minutes தான். திரும்ப வருவேன்!",
        ),
        Cat.SNOOZE_OK_2 to listOf(
            "Okay, இதுதான் last chance. இன்னொரு five minutes, அவ்வளவு தான்!",
        ),
        Cat.REFUSE to listOf(
            "No way {name}! ரெண்டு தடவை snooze ஆச்சு. போதும் தூக்கம், எழுந்திரு!",
            "மூணாவது snooze ஆ? Nothing doing! எழுந்திரு!",
        ),
        Cat.ESCALATE to listOf(
            "{name}... {name}... {name}! நான் நிறுத்தவே மாட்டேன்!",
            "உன் phone கூட உன்னை விட active ஆ இருக்கு!",
            "Blanket ஐ விடு {name}, உலகம் உனக்காக wait பண்ணுது!",
            "கண்ணை திற {name}, இல்லைன்னா நான் இன்னும் loud ஆ பேசுவேன்!",
        ),
        Cat.SING to listOf(
            "லா லா லா... Wake up {name}, wake up {name}, காலை ஆச்சு, எழுந்திரு! லா லா லா!",
            "டன் டன் டடன்... {name} இன்னும் தூங்குறாங்க... ஆனா இப்போ எழுந்திருக்க போறாங்க!",
        ),
        Cat.AWAKE_CHECK to listOf(
            "நிஜமா எழுந்துட்டியா? Prove பண்ணு: இன்னைக்கு என்ன கிழமை?",
        ),
        Cat.WRONG_DAY to listOf(
            "Wrong answer! இன்னும் தூக்கத்துல தான் இருக்க. எழுந்திரு!",
        ),
        Cat.AWAKE_ACK to listOf(
            "Super {name}! Have a great day. நாளைக்கு பார்ப்போம்!",
        ),
        Cat.EXCUSE to listOf(
            "Excuse எல்லாம் வேண்டாம், எழுந்திரு!",
            "அது நல்ல excuse தான், ஆனா still no. Get up!",
        ),
    )

    private val hinglish: Map<Cat, List<String>> = mapOf(
        Cat.GREETING to listOf(
            "Good morning {name}! उठो, time हो गया है!",
            "{name}, rise and shine! आज का दिन तुम्हारा wait कर रहा है।",
            "Hello {name}! Alarm की जगह आज मैं हूँ। चलो उठो!",
        ),
        Cat.BACK to listOf(
            "Five minutes खत्म {name}! फिर से हम।",
            "Time up {name}! अब उठो।",
        ),
        Cat.SNOOZE_OK_1 to listOf(
            "ठीक है, सिर्फ five minutes। फिर मिलते हैं!",
        ),
        Cat.SNOOZE_OK_2 to listOf(
            "Okay, ये last chance है। Five more minutes, बस!",
        ),
        Cat.REFUSE to listOf(
            "No way {name}! दो बार snooze हो गया। बहुत सो लिए, अब उठो!",
            "तीसरा snooze? बिल्कुल नहीं! Get up!",
        ),
        Cat.ESCALATE to listOf(
            "{name}... {name}... {name}! ये आवाज़ बंद नहीं होगी!",
            "तुम्हारा phone तुमसे ज़्यादा active है!",
            "Blanket छोड़ो {name}, दुनिया तुम्हारा wait कर रही है!",
            "आँखें खोलो {name}, वरना और loud होगा!",
        ),
        Cat.SING to listOf(
            "ला ला ला... उठ जा {name}, उठ जा {name}, सूरज निकल आया, उठ जा! ला ला ला!",
            "टन टन टनन... {name} अभी भी सो रहे हैं... पर अब उठने वाले हैं!",
        ),
        Cat.AWAKE_CHECK to listOf(
            "Prove करो कि तुम awake हो: आज कौन सा दिन है, बताओ!",
        ),
        Cat.WRONG_DAY to listOf(
            "Wrong answer! अभी भी नींद में हो। उठो!",
        ),
        Cat.AWAKE_ACK to listOf(
            "Super {name}! Have a great day. कल फिर मिलते हैं!",
        ),
        Cat.EXCUSE to listOf(
            "Excuses नहीं चलेंगे, उठो!",
            "Nice try, पर अब भी no। उठो!",
        ),
    )

    private val english: Map<Cat, List<String>> = mapOf(
        Cat.GREETING to listOf(
            "Good morning {name}! It's time to wake up.",
            "{name}, rise and shine! Today is waiting for you.",
            "Hello {name}! I'm your alarm today. Let's get up!",
        ),
        Cat.BACK to listOf(
            "Five minutes are over, {name}! I'm back.",
            "Time's up, {name}! Up you get.",
        ),
        Cat.SNOOZE_OK_1 to listOf("Okay, five more minutes. I'll be back!"),
        Cat.SNOOZE_OK_2 to listOf("Fine, but this is your last chance. Five more minutes, that's it!"),
        Cat.REFUSE to listOf(
            "No way, {name}! You've had two snoozes. You've had enough sleep. Get up!",
            "A third snooze? Absolutely not! Get up!",
        ),
        Cat.ESCALATE to listOf(
            "{name}... {name}... {name}! I am not stopping!",
            "Even your phone is more awake than you right now!",
            "Let go of the blanket, {name}. The world is waiting!",
            "Open your eyes, {name}, or I'm getting louder!",
        ),
        Cat.SING to listOf(
            "La la la... wake up {name}, wake up {name}, the sun is up, so up you get! La la la!",
            "Da da daaa... {name} is still sleeping... but not for long!",
        ),
        Cat.AWAKE_CHECK to listOf("Prove you're awake. What day is it today?"),
        Cat.WRONG_DAY to listOf("Wrong answer! You're still half asleep. Get up!"),
        Cat.AWAKE_ACK to listOf("Brilliant, {name}! Have a great day. See you tomorrow!"),
        Cat.EXCUSE to listOf(
            "No excuses. Get up!",
            "Nice try, but still no. Get up!",
        ),
    )
}
