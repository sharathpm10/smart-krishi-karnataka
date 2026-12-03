# Smart Krishi – Karnataka
## Online Kannada voice with Azure Speech (version 0.13.0)

**Why:** your laptop has no Kannada voice in Chrome or Edge, so **ಜೋರಾಗಿ ಓದಿ** could only show "no Kannada voice". This version can use **Microsoft Azure Speech** (official API, free F0 tier) when the device has no Kannada voice.

**Time:** about 25 minutes (most of it is the Azure sign-up).

---

## 0. How it works

1. **First choice: the device's own voice**, as before. On a phone with a Kannada voice, nothing is sent anywhere.
2. If the device has **no Kannada voice** and the server has an Azure key, the Kannada summary goes from **your backend** to Azure. The MP3 comes back and is played. Under the button it says **"ಕನ್ನಡ ಧ್ವನಿ: Microsoft Azure (ಆನ್‌ಲೈನ್)"**.
3. Without a key, everything works as in 0.12 (the message and English).

Safety and limits:
- The key is read only from `.env` (`AZURE_SPEECH_KEY`). It never goes to the browser and is never logged.
- Only the text being read (crop, market names, prices) is sent. No names or phone numbers of users.
- At most 1000 characters per request, and 60 requests per user per hour. The same text is played from memory instead of being fetched again, which saves your free quota.
- Voice: `kn-IN-SapnaNeural` (female). For the male voice, put `AZURE_SPEECH_VOICE=kn-IN-GaganNeural` in `.env`.

The free F0 tier gives a monthly allowance of characters for neural voices (0.5 million when I last knew; check Microsoft's pricing page). One read is about 300 characters, so that is well over a thousand reads a month.

What I tested: 65 backend tests pass, including 3 new ones against a fake Azure server. They check the SSML text, that the key is never returned, the cache, the limits and a refused key. The browser path was tested with a local fake Azure server. **I did not use a real Azure key**, so step 4 below is the first real test.

---

## 1. Copy the files and restart

1. Stop the backend and the frontend (**Ctrl + C** in their terminals).
2. Extract `smart-krishi-karnataka-v0.13.zip` into Downloads, then:
   ```
   robocopy "%USERPROFILE%\Downloads\smart-krishi-karnataka-v0.13\smart-krishi-karnataka" "C:\dev\smart-krishi-karnataka" /E
   ```
   Check for `Failed : 0`. Your `.env` is not touched.
3. Tests (optional but good):
   ```
   cd /d C:\dev\smart-krishi-karnataka\backend
   mvnw.cmd test
   ```
   Expected: `Tests run: 65, Failures: 0, Errors: 0`.

## 2. Get a free Azure Speech key

Do this yourself in the browser. **Never paste the key in this chat or in WhatsApp.**

1. Go to **https://azure.microsoft.com/free/students** and choose **Start free**. Azure for Students normally needs **no credit card**.
   - **First try Sign in** (not "Create one") with your college email. If it opens your college (Microsoft 365) login page, use your college email password.
   - If Microsoft says *"You can't sign up with a work or school email"* or the account doesn't exist: click **Create one** with your **personal Gmail** instead. Continue the sign-up, and when it asks you to **verify academic status**, enter your college email and type in the code Microsoft sends to your college inbox.
   - If a page asks for a credit card, you are on the normal "Azure free account" page, not the students one. Go back to the students link.
2. Open **https://portal.azure.com**.
3. In the top search bar type **Speech** and choose **Speech services** (under Azure AI services). Click **+ Create**.
4. Fill in:
   - **Subscription:** Azure for Students
   - **Resource group:** click *Create new* → `smart-krishi`
   - **Region:** **Central India** (if F0 is not offered there, choose **South India** or **East US** and remember which one)
   - **Name:** something unique, e.g. `smartkrishi-speech-yourname`
   - **Pricing tier:** **Free F0**
5. **Review + create**, then **Create**. Wait for "Your deployment is complete", then **Go to resource**.
6. In the left menu open **Keys and Endpoint** (it may be under *Resource Management*). You see **KEY 1** and **Location/Region** (for example `centralindia`).

## 3. Put the key in `.env`

1. In VS Code open your `.env`, the same file that has `DATA_GOV_IN_API_KEY`.
2. Add two lines at the end (copy KEY 1 with the copy button; no spaces, no quotes):
   ```
   AZURE_SPEECH_KEY=paste-key-1-here
   AZURE_SPEECH_REGION=centralindia
   ```
   Use the region you saw in step 2.6, written in lowercase with no spaces (for example `southindia` or `eastus`).
3. Save. **Do not screenshot this file.**
4. Check that git ignores it:
   ```
   cd /d C:\dev\smart-krishi-karnataka
   git status
   ```
   `.env` must **not** be in the list.

## 4. Start and test

1. Start the backend (if **port 8080 is in use**, stop the old one first):
   ```
   for /f "tokens=5" %a in ('netstat -ano ^| findstr :8080 ^| findstr LISTENING') do taskkill /PID %a /F
   ```
   ```
   cd /d C:\dev\smart-krishi-karnataka\backend
   mvnw.cmd spring-boot:run
   ```
   Health: http://localhost:8080/api/health shows `"version":"0.13.0"`.
2. Start the ML service and `npm run dev` in `frontend` as usual.
3. Open http://localhost:5173, press **Ctrl + Shift + R**, log in, click **ಕನ್ನಡ**.
4. **ಮಾರುಕಟ್ಟೆ ದರಗಳು** → **ಜೋರಾಗಿ ಓದಿ**. Sound on.
   - ✅ You hear Kannada, and under the button you see **ಕನ್ನಡ ಧ್ವನಿ: Microsoft Azure (ಆನ್‌ಲೈನ್)**.
   - ⚠ "ಸರಿಯಾಗಿ ಹೊಂದಿಸಿಲ್ಲ (…ಕೀಯನ್ನು ಪರಿಶೀಲಿಸಬೇಕು)": the key or region is wrong. Check both lines in `.env` and restart the backend. The backend terminal also prints `Azure Speech refused the key`.
   - ⚠ Still "no Kannada voice installed": the backend did not see the key. Make sure the lines are in the right `.env`, then restart the backend.
5. Try **ನಿವ್ವಳ ಆದಾಯ** → **Compare markets** → **ಜೋರಾಗಿ ಓದಿ** as well.

Tell me what you heard. Do not send the key, and do not send a screenshot of `.env`.

## 5. Save in git and push

```
cd /d C:\dev\smart-krishi-karnataka
git status
```
**`.env` must NOT be in the list.** Then:
```
git add .
git commit -m "v0.13.0: optional online Kannada voice (Azure Speech)"
git push
```
Teammates who want the Kannada voice make **their own** key (or leave it empty). Never share yours.
