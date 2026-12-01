# Smart Krishi – Karnataka
## Phase 5: Crop listings, offers and negotiation, orders, transport

**Before you start:** Phase 4 works on your laptop and is committed (`48a7a08`).
**Time:** about 45 minutes.

---

## 0. What Phase 5 adds

| Feature | How it works | Where in the code |
|---|---|---|
| **Crop listings** | A farmer lists a crop: variety, grade, quantity (quintal), optional asking price, available-from date, village, notes. The pickup point is the saved farm location (Phase 4), otherwise the district centre. The farmer can withdraw a listing, which closes its open offers. | `FarmerListingsPage.tsx` → `/api/farmer/listings` → `ListingService` |
| **Marketplace** | Buyers see OPEN listings that still have quantity left, filtered by crop and district. Phone numbers are **not** shown here. | `MarketplacePage.tsx` → `GET /api/buyer/listings` |
| **Offers and negotiation** | Only **verified (ACTIVE)** buyers can make an offer. Then it goes in turns: whoever moved last waits; the other side can **accept, counter (new price or quantity) or reject**. The buyer can withdraw at any time. Every step is saved and shown as a history. One open offer per buyer per listing. | `OfferService.java`, `offers` + `offer_events` tables |
| **Orders** | Accepting creates an order and reduces the listing's remaining quantity. At 0 the listing becomes SOLD and other open offers are closed. Now **both sides see each other's phone number**. Either side can cancel until pickup; the quantity goes back to the listing. The buyer marks the crop as received. | `OrderService.java`, `OrdersPage.tsx` |
| **Transport requests** | From an order, the farmer or buyer requests a vehicle: type, rate per km, and the market to deliver to. The fare is calculated **once, when the request is made**, and saved with its formula. | `TransportService.request` |
| **Transporters** | Add vehicles (registration like `KA05AB1234`, capacity). **Verified** transporters see open trips (no phones or exact location before accepting), accept with a vehicle big enough, and then see both contacts and an OpenStreetMap route link. They mark the trip picked up and delivered. | `TransporterTripsPage.tsx`, `/api/transport/**` |
| **Audit** | Listing created/withdrawn, every offer move, order cancel/deliver, vehicle added, transport requested/accepted/status changes, all go to the audit log. | `AuditService` |

### The rules that keep it fair and safe (good for your viva)
- **No overselling.** When an offer is accepted, the listing row is **locked** (`SELECT ... FOR UPDATE`) inside one transaction. Two buyers accepting at the same moment can never buy the same quintals twice. A test checks this.
- **One transporter wins.** Accepting a trip is `UPDATE ... WHERE status = 'OPEN'`. If two transporters press Accept together, only one row update succeeds; the other gets "Another transporter already took this trip".
- **Turns.** You cannot accept your own offer, or counter twice in a row (`NOT_YOUR_TURN`).
- **Verification is checked every time,** from the database, not from the login token. A buyer suspended after making an offer cannot get it accepted (`COUNTERPART_NOT_ACTIVE`).
- **Privacy.** Phone numbers are shown only after an order exists. Transporters see the village and district before accepting, and exact points only after.
- **No payments in the app.** The order records the agreed price; the page says so. Nothing is promised about profit.

### The transport fare formula (put this in your report)
```
trips = quantity ÷ capacity of the chosen vehicle type, rounded UP
        (pickup 15 q, mini truck 40 q, truck 90 q)
fare  = trips × distance (km) × rate (₹ per km)
```
The distance is the OSRM road distance if `OSRM_BASE_URL` is set, otherwise straight line × 1.3 (Phase 4). The method is saved with the request and shown on the page.
**Worked example (from the screenshots):** 30 q of tomato from Maddur to Bengaluru APMC by mini truck: 30 ÷ 40 → 1 trip; 95.8 km (estimate) × ₹32/km = **₹3,066**.
The suggested rate is labelled as an assumption; the requester types the rate they agreed.

### How a deal flows
```
Farmer lists 50 q ──► Buyer offers ₹2,000 × 30 q ──► Farmer counters ₹2,200
                                                         │
                          Buyer accepts ◄────────────────┘
                               │  (listing locked, 50 → 20 q left, order created, phones shared)
                               ▼
              Order ──► Transport request (fare fixed) ──► Transporter accepts
                               │                                │
                    Buyer marks received ◄── Delivered ◄── Picked up
```

---

## 1. Update your project files

Phase 5 only adds and changes files.

1. Download **`smart-krishi-karnataka-phase5.zip`** and extract it to `C:\dev\tmp`.
2. **Stop the backend** (`Ctrl + C` in its terminal). If you're not sure it stopped, run:
   ```
   powershell -Command "Stop-Process -Id (Get-NetTCPConnection -LocalPort 8080 -State Listen).OwningProcess -Force"
   ```
3. Copy the files:
   ```
   cd /d C:\dev\smart-krishi-karnataka
   xcopy /e /y /i C:\dev\tmp\smart-krishi-karnataka C:\dev\smart-krishi-karnataka
   rmdir /s /q C:\dev\tmp
   git status
   ```
   `.env` must **not** be in the `git status` list.

No `.env` change and no `npm install` are needed.

---

## 2. Backend: tests, then start

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
You should see **`Tests run: 38, Failures: 0`** and **BUILD SUCCESS**. The 5 new tests are in `TradeIntegrationTest`:
1. Negotiation follows turns; accepting creates an order with the other side's phone number.
2. You cannot sell more than listed; sold out closes the other offers.
3. Cancelling an order gives the quantity back; withdrawing a listing closes its offers.
4. Transport fare matches the formula; vehicle checks; only one transporter gets the trip; pickup blocks cancelling.
5. Roles are enforced (a buyer cannot create listings, etc.), bad input is rejected, a suspended buyer cannot close a deal.

Then start the backend:
```
mvnw.cmd spring-boot:run
```
Look for `Migrating schema ... to version "5 - listings offers orders transport"`, then `now at version v5`, then `Started SmartKrishiApplication`.

---

## 3. Frontend

If it is still running, it picks up the changes by itself. Otherwise run `npm run dev` in `frontend`. Open http://localhost:5173 and press **Ctrl + F5**. The home page should say **v0.5.0**.

---

## 4. Test it (20 minutes)

You need three accounts: your **farmer**, your verified **buyer** (from Phase 2), and a **transporter**. Log out and in between steps (or use a normal window and an InPrivate/Incognito window at the same time).

**A. Farmer lists a crop.** Log in as the farmer → **My listings** (top menu). Fill in: Tomato, variety Hybrid, grade A, quantity **50**, asking price **2400**, notes. Click **Publish listing**.
✅ "Listing published" and the listing shows **50 / 50 q**. (Screenshot `02`.)

**B. Buyer makes an offer.** Log in as the buyer → **Marketplace** → **Make an offer** on your tomato. Price **2000**, quantity **30**, a message. It shows the total (₹60,000) before you send. Click **Send offer**.
✅ "Offer sent to the farmer", and it appears under **My open offers** with "Waiting for the other side". (Screenshots `03`, `04`.)

**C. Farmer counters.** As the farmer → **My listings** → the offer says **Your turn** → **Counter-offer** → price **2200** → **Send counter-offer**.

**D. Buyer accepts.** As the buyer → **Marketplace** → open **Negotiation history** (2 steps) → **Accept**.
✅ "Deal accepted". As the farmer, the listing now shows **20 / 50 q**. (Screenshots `05`, `06`.)

**E. Order and transport.** As the buyer → **Orders**. You see the farmer's name and **phone number**. Click **Request transport**: mini truck, rate 32, deliver to Bengaluru APMC. Read the formula line, then **Send transport request**.
✅ The order shows `1 trip(s) × … km × ₹32/km = ₹…`. (Screenshots `07`, `08`.)

**F. Transporter.** Register a new **Transport provider** account (any free mobile number; driving licence like `KA0520210012345`). Go to **Trips** → add a vehicle: Mini truck, `KA05AB1234`, 40. You see the yellow "waiting for verification" box and no open trips. (Screenshot `09`.)

**G. Admin verifies.** Log in as admin → **Verify** the transporter.

**H. Transporter takes the trip.** Log in as the transporter → **Trips** → the open request shows route, fare and formula, **no phone numbers** → **Accept trip**.
✅ Under **My trips**: both phone numbers and **Open route in OpenStreetMap**. Click **Mark picked up**. (Screenshots `10`, `11`.)

**I. No cancel after pickup.** As the farmer → **Orders**: the transport shows **Picked up**, and there is no "Cancel order" button any more. (Screenshot `12`.)

**J. Finish.** Transporter → **Mark delivered**. Buyer → **Orders** → **Mark crop as received**. ✅ The order is **Delivered**. (Screenshot `13`.)

**K. Kannada.** Click **ಕನ್ನಡ**. Every new page and button is in Kannada. (Screenshot `14` is the phone view.)

**L. Audit.** Admin dashboard → Recent activity shows LISTING_CREATED, OFFER_MADE, OFFER_COUNTERED, OFFER_ACCEPTED, TRANSPORT_REQUESTED, TRANSPORT_ACCEPTED and so on.

Send me screenshots of **D** (farmer listing at 20 / 50), **E** (order with transport fare) and **H** (transporter's trip with contacts).

---

## 5. Save your work

```
cd /d C:\dev\smart-krishi-karnataka
git status
git add .
git commit -m "Phase 5: crop listings, turn-based offers, orders, vehicles and transport requests"
git log --oneline -3
```
Check that `.env` is not in the `git status` list before `git add`.

---

## 6. Troubleshooting

| Problem | Fix |
|---|---|
| Buyer gets "Your account must be verified by the admin" | Admin dashboard → Verify the buyer, then the buyer logs out and in (or refreshes). |
| "You already have an open offer on this listing" | Answer or withdraw that offer first (Marketplace → My open offers). |
| "Wait for the other side to answer" | It is not your turn; the other side made the last move. |
| "This is more than the quantity still available" | Another buyer already bought part of the listing. Lower the quantity, or the farmer counters with a smaller quantity. |
| Transporter sees no open trips | The account must be verified, and a farmer or buyer must have requested transport for an order. Click **Refresh**. |
| "This vehicle is too small" | Capacity × trips must be at least the quantity. Add a bigger vehicle. |
| `Port 8080 was already in use` | The old backend is still running. Use the PowerShell line in section 1. |
| `Validate failed: Migrations have failed validation` | You edited an old migration file. Restore it with `git checkout -- backend/src/main/resources/db/migration`. |

---

## 7. Honest limitations (for your report)

- No payment, escrow or invoice: the app only records the agreed price. Settlement happens outside the app.
- Quality grade is the farmer's own description; there is no inspection.
- There are no notifications yet; users see new offers when they open the page (alerts come in Phase 7).
- The suggested transport rates are assumptions, and distances are estimates unless OSRM is configured.
- Buyer matching (suggesting listings to buyers) comes in Phase 6.
