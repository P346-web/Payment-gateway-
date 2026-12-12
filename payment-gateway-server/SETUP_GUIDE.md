# Okwin Own Payment Gateway — Complete Self-Hosted Setup

Ab aapko **Razorpay ya Cashfree ki koi zaroorat nahi hai**. Is folder (`/payment-gateway-server`) me **aapka khud ka 100% Own Payment Gateway** bana diya gaya hai, jisme:
- **Khud ka Hosted Checkout Page** (`/pay/:orderId`) + Dynamic UPI QR Code (zero external dependency)
- **Khud ka Merchant Admin Dashboard** (`/admin`) — jahan se aap live orders **Verify Paid (Auto-Credit Wallet)**, **Mark Failed**, **Cancel Management**, aur **1-Click Firestore Connect** kar sakte hain
- **Duplicate UTR Blocker** — ek 12-digit UTR number dobara kisi aur order me use nahi ho sakta
- **Automatic UPI Notification Auto-Verify** (`/api/webhooks/upi-alert`) — merchant phone par payment aate hi 2–4 second me wallet credit ho jaata hai
- **Automatic Order Expiry** — 5 minute me payment nahi aane par order automatically **Failed** mark ho jaata hai

---

## Step 1: Firebase Service Account Key Nikalein

1. [Firebase Console](https://console.firebase.google.com/) me apna project (`okwin-esports`) kholein.
2. **Project Settings -> Service accounts -> Generate new private key** par click karke JSON file download karein.

---

## Step 2: Apna Gateway Server Deploy Karein (Render / Railway / Cloud Run)

1. Repo me `payment-gateway-server` folder ko deploy karein (**Root Directory**: `payment-gateway-server`, **Build**: `npm install`, **Start**: `npm start`).
2. Hosting dashboard me ye **Environment Variables** set karein:
   - `GATEWAY_PROVIDER` = `okwin_gateway`
   - `FIREBASE_SERVICE_ACCOUNT_JSON` = Step 1 wali JSON
   - `MERCHANT_UPI_ID` = `Merchant@nyes` (aapka merchant UPI ID)
   - `MERCHANT_NAME` = `Okwin eSports`
   - `ADMIN_PANEL_SECRET` = koi strong secret password (e.g. 20+ chars) `/admin` dashboard login ke liye
   - `CHECKOUT_SIGNING_SECRET` = koi alag 32+ char random secret string
   - `UPI_WEBHOOK_SECRET` = UPI alert forwarder ke liye secret string
   - `PUBLIC_BASE_URL` = aapka deployed HTTPS URL (jaise `https://okwin-gateway.onrender.com`)

---

## Step 3: Apne Gateway Admin Console (`/admin`) Se App Ko Connect Karein

1. Browser me `https://aapka-server-url/admin` kholein aur `ADMIN_PANEL_SECRET` se login karein.
2. Upar **"Connect Gateway to App"** box me apna `https://aapka-server-url` aur `MERCHANT_UPI_ID` check karke **"Connect Gateway to App"** button dabaiye.
3. Ye automatically Firestore ke `settings/paymentGateway` ko update kar dega — **already installed Okwin eSports APK** turant aapke khud ke gateway se chalne lagega!

---

## Step 4: 100% Automatic Verification (Merchant Phone Se)

Jab user QR scan karke ya UPI app se `Merchant@nyes` par payment karega:
- **Option 1 (Full Auto — Phone Notification Forwarder)**: Apne merchant phone par **MacroDroid / Tasker** lagayein jo PhonePe Business / Paytm Business / GPay Business / Bank SMS alert ko is endpoint par forward kare:
  - URL: `https://aapka-server-url/api/webhooks/upi-alert`
  - Header: `x-webhook-secret: <UPI_WEBHOOK_SECRET>`
  - JSON Body: `{ "title": "{notif_title}", "note": "{notif_text}" }`
  - Server automatically text me se `OKW...` Order ID, `₹` amount aur 12-digit UTR nikal kar user ka Deposit Wallet credit kar dega!
- **Option 2 (One-Click Merchant Verification)**: Player app ya checkout page par 12-digit UTR daalta hai -> `/admin` console me **Verify Paid** par 1 click karte hi wallet turant credit hota hai aur player ke phone par green **Payment Successful** screen aa jaati hai.

---

## Step 5: Naye Firebase Project Me Keval Payment Gateway Deploy Kaise Karein

Agar aapko **ek bilkul naye Firebase project** me **keval Payment Gateway** deploy karna hai (User app se alag):

1. **Naya Firebase Project Banayein**:
   - [Firebase Console](https://console.firebase.google.com/) -> **Create a project** (jaise `okwin-pay-gateway`).
   - **Build -> Authentication -> Get started -> Email/Password** enable karein aur apna Merchant email/password user banayein (uski **User UID** copy kar lein).
   - **Build -> Firestore Database -> Create database** enable karein.
   - Firestore me `gateway_merchants` collection ke andar apni **User UID** naam ka ek document banayein (`{ active: true }`) taaki sirf aapka merchant account gateway verify/cancel kar sake.
2. **Firestore Rules, Indexes & Gateway Server Deploy Karein** (is folder ke andar se):
   ```bash
   cd payment-gateway-server
   firebase login
   firebase use --add   # apna naya project select karein
   firebase deploy --only firestore
   ```
   - Backend (`/admin`, `/pay/:orderId`, `/api/webhooks/upi-alert`) ko **Firebase App Hosting** (`apphosting.yaml` included hai — Root Directory: `payment-gateway-server`) ya **Cloud Run / Render** par deploy karein, aur naye project ka Service Account JSON set karein.
3. **Okwin Gateway Android App (`Okwin-Payment-Gateway-APK`) Ko Naye Project Se Connect Karein**:
   - Firebase Console -> **Project Settings -> General -> Your apps** se naye project ka **Project ID** aur **Web API Key** copy karein.
   - Phone me **Okwin Gateway** APK kholein -> Login screen par **"Use New Firebase Project"** switch ON karein -> **New Firebase Project ID** aur **Firebase Web API Key** daal kar apne merchant email/password se sign in karein (APK dubara build karne ki zaroorat nahi!).

