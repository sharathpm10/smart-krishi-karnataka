# Smart Krishi – Karnataka
## Install on phone and work offline (version 0.15.0)

**What's new**
- **Install the app** like a normal app, with its own icon and no browser bar.
  - **Android and Windows (Chrome or Edge):** a **📲 Install app** button appears in the header.
  - **iPhone (Safari):** the same button shows the steps: Share → **Add to Home Screen**.
- **Offline:** the app opens without internet, and the **prices and weather you saw last** can still be read. A yellow strip says
  *"You are offline. Showing prices and weather saved on this phone at 8:15 AM. They may be old."*
- **If the server is down**, it shows the same saved copy and says *"The server cannot be reached."*

**Time:** about 20 minutes for the laptop. Add 10 minutes for a phone.

---

## 0. How it works (for your viva)

This is a **PWA (Progressive Web App)**: the same React app, plus two files.

1. **`frontend/public/manifest.webmanifest`** gives the app name, icons, theme colour and `"display": "standalone"`. That's what makes the browser offer "Install".
2. **`frontend/public/sw.js`** is a **service worker**, a small script the browser runs in the background. It sits between the app and the network:
   - **The app itself** (HTML, JS, CSS, fonts, icons) is saved on install, so the app opens offline.
   - **Public data only** is saved: crops, markets, districts, latest prices, the price map, price history and weather. The rule is **network first**: when online you always get fresh data, and the saved copy is used only when there is no answer. Each saved answer gets a time stamp (`X-SK-Saved-At`), and that's what the yellow strip shows.
   - **Never saved:** login, profiles, listings, orders, notifications, and anything that is not a GET. Those need the server.
3. **Login offline:** your own user details are kept on the device, so you stay logged in while offline. The server still checks your token on every request once it's reachable again.
4. **Log out** removes the saved user details and the saved prices and weather from the device.
5. **The service worker runs only in the built app** (`npm run build`). In `npm run dev` it's off on purpose, so saved copies never hide your code changes.

**Browser rule (important):** a service worker works only on **https** or on **localhost**.
- Laptop at `http://localhost:4173`: works fully.
- Phone at `http://192.168.x.x:4173`: the app works online, but **install and offline need https**. Android has a developer switch for this (step 4). iPhone has none, so it needs an https link (step 5).

What I tested in the sandbox (Chrome, phone-size screen):
- The app installs: Chrome reported no installability problems.
- It opens offline, the prices and weather pages show their saved copies with the yellow strip, and you stay logged in.
- Pages that need the server, such as net return, say they can't reach it.
- The strip disappears when back online, and logging out clears the saved data.
- The iPhone install steps appear on an iPhone-size Safari screen.
- All 68 backend tests still pass.

**Not tested: a real Android phone, a real iPhone, and the Cloudflare link.** Your phone is the first real test.

Screens: `docs/guides/pwa-screens/`.

---

## 1. Copy the files and restart the backend

1. Stop the backend and the frontend (**Ctrl + C**).
2. Extract `smart-krishi-karnataka-v0.15.zip` into Downloads, then:
   ```
   robocopy "%USERPROFILE%\Downloads\smart-krishi-karnataka-v0.15\smart-krishi-karnataka" "C:\dev\smart-krishi-karnataka" /E
   ```
   Check for `Failed : 0`. Nothing new goes in `.env`.
3. Start the backend as usual. If port 8080 is busy, stop the old one first:
   ```
   for /f "tokens=5" %a in ('netstat -ano ^| findstr :8080 ^| findstr LISTENING') do taskkill /PID %a /F
   cd /d C:\dev\smart-krishi-karnataka\backend
   mvnw.cmd spring-boot:run
   ```
   Health: http://localhost:8080/api/health shows `"version":"0.15.0"`.

## 2. Build and start the installable version

In a **new** terminal:
```
cd /d C:\dev\smart-krishi-karnataka\frontend
npm run build
npm run preview -- --host
```
It prints two addresses, for example:
```
➜  Local:   http://localhost:4173/
➜  Network: http://192.168.1.7:4173/
```
Keep this terminal open. The **Network** address is for your phone, and yours will be different.
If Windows Firewall asks about **Node.js**, allow it on **Private networks** only.

(For normal coding, keep using `npm run dev` on port 5173.)

## 3. Laptop: install and test offline (Edge)

1. Open **http://localhost:4173** in Edge and log in as a farmer.
2. Visit **ಮಾರುಕಟ್ಟೆ ದರಗಳು** and **ಹವಾಮಾನ** once while online, so they get saved.
3. Click **📲 ಆ್ಯಪ್ ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಿ** in the header, then **Install**. The app opens in its own window and appears in the Start menu.
   (If the button isn't there, use Edge's address bar icon "App available", or **⋯ → Apps → Install this site as an app**.)
4. **Test offline:**
   - Press **F12** → **Network** tab → change "No throttling" to **Offline** → press **F5**.
   - ✅ The app still opens, the yellow strip says **ನೀವು ಆಫ್‌ಲೈನ್‌ನಲ್ಲಿದ್ದೀರಿ**, and prices and weather show the saved copy (compare `pwa-screens/01-prices-offline-kn.png`).
   - Net return says it can't reach the server. That's correct, because it needs fresh prices.
   - Set Network back to **No throttling** and press **F5**. The strip disappears.
5. **Test "server down":** stop the backend (**Ctrl + C**) and refresh. The strip says **ಸರ್ವರ್ ಸಂಪರ್ಕ ಸಿಗುತ್ತಿಲ್ಲ**, and saved prices and weather still show. Then start the backend again.

## 4. Android phone (same Wi-Fi as the laptop)

1. On the phone, open **Chrome** → `http://192.168.x.x:4173` (your Network address). Log in. Online use works now.
2. For **install + offline** over http, turn on Chrome's developer switch for your laptop address only:
   - In the phone's Chrome address bar type `chrome://flags`, search **insecure origins**.
   - Find **"Insecure origins treated as secure"**, type `http://192.168.x.x:4173` (your address), set it to **Enabled**, tap **Relaunch**.
3. Open the address again and tap **📲 ಆ್ಯಪ್ ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಿ** → **Install**. The Smart Krishi icon appears on the home screen.
4. Open prices and weather once, then turn on **Airplane mode** and open the app from its icon. You should see the yellow strip and the saved data.

(Or use the https link from step 5. It works on Android too, without the flag.)

## 5. iPhone

**Online + home-screen icon (no setup):**
1. On the iPhone, open **Safari** (not Chrome) → `http://192.168.x.x:4173`.
2. Tap **📲 ಆ್ಯಪ್ ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಿ** to see the steps, or directly: **Share** (square with an up arrow) → **Add to Home Screen** → **Add**.
3. The icon opens the app full-screen. Over plain http, **offline won't work** on iPhone. That's Apple's rule.

**Offline on iPhone, for your demo: a temporary https link (free, no account)**
1. On the laptop, install Cloudflare's tunnel tool once:
   ```
   winget install --id Cloudflare.cloudflared
   ```
   Then close and reopen the terminal.
2. With `npm run preview` still running, in another terminal:
   ```
   cloudflared tunnel --url http://localhost:4173
   ```
   After a few seconds it prints a link like `https://some-random-words.trycloudflare.com`.
3. Open **that https link** in Safari on the iPhone → log in → open prices and weather → **Share → Add to Home Screen**.
4. Turn on **Airplane mode** and open the app from the icon. The saved prices and weather should show with the yellow strip.

⚠ **Safety while the link is running:**
- **Anyone who has the link can open your app.** Don't post it anywhere.
- Use only **demo accounts** (not real farmer data).
- Press **Ctrl + C** in the cloudflared terminal as soon as the demo is over, and the link stops working.
- The link changes every time you start it.

## 6. Save in git and push

```
cd /d C:\dev\smart-krishi-karnataka
git status
```
**`.env` must NOT be listed** (and `frontend/dist` should not appear either; it's ignored). Then:
```
git add .
git commit -m "v0.15.0: install on phone (PWA) and offline prices and weather"
git push
```

Send me: a screenshot of the installed app window on the laptop, and the offline screen. If you try a phone, tell me which one (Android or iPhone) and what happened.
