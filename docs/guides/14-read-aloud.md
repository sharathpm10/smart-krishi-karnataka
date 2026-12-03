# Smart Krishi – Karnataka
## Read aloud in Kannada and English (version 0.12.0)

**Before you start:** version 0.11.0 (price map) runs on your laptop.
**Time:** about 10 minutes.

---

## 0. What is new

A **🔊 Read aloud** button (Kannada: **ಜೋರಾಗಿ ಓದಿ**) now appears in three places:

| Page | What it reads |
|---|---|
| **Market prices** | The crop and the top 3 markets: price per quintal, and whether it is today's, yesterday's or an older price |
| **Price map** (above the list) | The same, for the markets on the map |
| **Net return** (in the green "best market" box) | The best market, the estimated net return after costs, the distance, and the difference from the nearest market |

It always says when a price is **DEMO**, and it ends with "this is an estimate, not a promise".

How it works:
- It uses the **device's own voice** (the browser's Web Speech API). Nothing is sent to any server, and no API key is needed.
- **Kannada needs a Kannada voice on the device.** If there is none, the app says "ಈ ಸಾಧನದಲ್ಲಿ ಕನ್ನಡ ಧ್ವನಿ ಇನ್‌ಸ್ಟಾಲ್ ಆಗಿಲ್ಲ" and offers to read in English instead. It never reads Kannada text with a wrong voice.
- Press the button again (**⏹ Stop**) to stop.

Where a Kannada voice is likely (check on your own devices, I could not test real voices):
- **Android phone, Chrome:** usually works if *Speech Services by Google* has Kannada. To check: Settings → search "Text-to-speech" → Preferred engine → Speech Services by Google → Language → Kannada (download it if asked).
- **Windows laptop:** Chrome often has no Kannada voice, so you will see the "no Kannada voice" message. **Microsoft Edge** may offer an online Kannada voice. Try the same page in Edge.

Checks I did: in Chrome with a stand-in voice engine that records what would be spoken. I checked English prices and net return, Kannada with a Kannada voice, and Kannada without one (message plus English fallback). There were no console errors. The sandbox has no real voices, so **you are the first to hear it.**

No database change. No new library, so no `npm install` this time.

---

## 1. Stop the backend and the frontend

Press **Ctrl + C** in each terminal (type `Y` if asked).

## 2. Copy the files

1. Extract `smart-krishi-karnataka-v0.12.zip` into Downloads (**Extract All… → Extract**).
2. In the VS Code terminal (cmd), paste this whole line:
   ```
   robocopy "%USERPROFILE%\Downloads\smart-krishi-karnataka-v0.12\smart-krishi-karnataka" "C:\dev\smart-krishi-karnataka" /E
   ```
   You should see `Failed : 0`.

## 3. Start everything (3 terminals)

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd spring-boot:run
```
```
cd /d C:\dev\smart-krishi-karnataka\ml-service
.venv\Scripts\activate
uvicorn app.main:app --reload --port 8000
```
```
cd /d C:\dev\smart-krishi-karnataka\frontend
npm run dev
```
http://localhost:8080/api/health should show `"version":"0.12.0"`.

## 4. Try it

1. Open http://localhost:5173, press **Ctrl + Shift + R**, and log in as a farmer. Turn the laptop sound on.
2. **Market prices** → **🔊 Read aloud**. You should hear the top 3 tomato prices in English.
3. **Net return** → **Compare markets** → **🔊 Read aloud** in the green box.
4. Switch to **ಕನ್ನಡ** and press **ಜೋರಾಗಿ ಓದಿ**. You will either hear Kannada, or see the "no Kannada voice" message with **ಬದಲಿಗೆ ಇಂಗ್ಲಿಷ್‌ನಲ್ಲಿ ಓದಿ**.
5. Optional: try the same in **Microsoft Edge**, and on your phone (phone and laptop must be on the same Wi-Fi; that needs extra setup, so skip it if it is not easy).

**Tell me:** did English play, and did Kannada play or show the message?

## 5. Save in git and push

```
cd /d C:\dev\smart-krishi-karnataka
git status
```
Check that **`.env` is NOT in the list**. Then:
```
git add .
git commit -m "v0.12.0: read aloud in Kannada and English"
git push
```
