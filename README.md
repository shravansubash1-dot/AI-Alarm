# AI Alarm — Android prototype

A talking alarm that greets you by name, accepts two snoozes, refuses the third, argues, sings, gets louder, and only stops when you prove you're awake by saying what day it is.

## How it keeps costs near zero
| Piece | How | Cost |
|---|---|---|
| Alarm voice lines (~25) | Voiced **once** with Sarvam Bulbul v4 Flash and stored on the phone | ~₹3–4 one-time |
| Tomorrow's fresh greeting | Written by Sarvam-105B and voiced right after you wake up, played offline next morning | ~₹0.3/day |
| Listening | Phone's built-in speech recognition | ₹0 |
| "Snooze" / "I'm up" | Simple rules on the phone, no AI call | ₹0 |
| Live comebacks to excuses | Sarvam-105B + Bulbul, capped at 4 per morning | ~₹0.5–1.5 per reply used |
| No internet / no key | Phone's built-in (robotic) voice + alarm tone | ₹0 |

The settings screen shows a live **₹ per morning** meter so you can see the real cost.

## Getting the app onto your phone
**GitHub route:** every push to `main` builds the APK automatically (Actions tab → "Build APK"). Download it from the repo's **Releases** section on your phone, open it, and allow "Install unknown apps" when asked.

**Android Studio route:** open this folder in Android Studio, plug in your phone with USB debugging on, press Run.

## First-time setup (on the phone)
1. Enter your name, wake-up time, voice (male/female) and language style.
2. Paste your Sarvam API key (from sarvam.ai). It's stored only on the phone.
3. Tap **Save & set alarm**, then **Prepare voice lines**.
4. Tap **Allow lock-screen alarm** and **Stop battery saver killing the alarm**.
5. On Xiaomi/Redmi/POCO, Vivo, Oppo, Realme: also turn on **Autostart** for AI Alarm in the phone's security/app settings.
6. Tap **Test alarm in 10 seconds** and lock the phone.

## What to test (2 weeks)
- Does it ring on time with the phone locked, on battery saver, overnight, and after a restart?
- Does it hear "five more minutes" / "innum konjam" / "I'm up" reliably?
- Does the Tanglish voice sound natural? If not, try other voices under **Advanced** (speaker ID + voice language), then tap **Prepare voice lines** again.
- Is it still fun on day 10, or annoying?
- What does the ₹ per morning meter say?

## Known limitations of this prototype
- Android only. iPhones can't start listening from the lock screen.
- Listening uses Indian English recognition by default; Tamil words in Tanglish may be misheard. Try `ta-IN` under Advanced → listening language.
- The "songs" are sing-song spoken lines, not real music.
- No accounts, payments or backend yet; everything lives on the phone.

## Where things are
`app/src/main/java/com/aialarm/proto/`
- `AlarmActivity.kt` — the wake-up conversation (snooze rules, escalation, awake check, live replies)
- `Lines.kt` — every pre-written line, in Tanglish, Hinglish and English. Edit freely.
- `SarvamClient.kt` — voice + AI calls
- `AlarmScheduler.kt`, `AlarmReceiver.kt`, `BootReceiver.kt` — reliable alarm scheduling
- `MainActivity.kt` — settings screen and cost meter
