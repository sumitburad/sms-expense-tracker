# Expense Tracker (SMS)

Android app that reads bank, card and UPI SMS on the phone, turns them into a list of income and expenses, sorts them into categories, and shows trends and budgets.

## Phase 1 (this version)
- Reads the last 6 months of SMS on first start, and each new bank SMS as it arrives
- Skips OTPs, offers, bill reminders, failed and future debits, and anything from a personal number
- Removes the same payment reported twice (for example by the bank and by the UPI app)
- Sorts payments into categories and learns when you change one for a merchant
- Monthly summary, daily list with search, 6-month trends, budgets with alerts
- Cash entries you add yourself; "leave out of totals" for transfers between your own accounts
- Everything stays in a private database on the phone. Nothing is uploaded.

## Coming next
- Phase 2: split a payment with contacts, balances per person, reminders by WhatsApp or SMS with a UPI pay link
- Phase 3: web view with sync of the sorted payments only (never raw SMS), for iPhone users

## Building
Every push to `main` runs the tests, builds a test APK in GitHub Actions and publishes it as a prerelease named `test-N` (file `expense-tracker-test.apk`).
No Android Studio needed.

## Ownership
The app belongs to Mr Subhash Burad. Sumit Burad builds and manages it with access he is given:
- GitHub: the code lives in a free GitHub organization owned by Mr Subhash Burad, with Sumit as an owner.
- Google Play: published from Mr Subhash Burad's Play Console developer account, with Sumit invited as a user.
- Nobody shares passwords; each person signs in with their own account.
- The Play release signing key is made later with Play App Signing and is never stored in this repo.

## Play Store notes
- READ_SMS and RECEIVE_SMS need the Play Console Permissions Declaration under "SMS-based money management".
- The app shows a clear notice before asking for SMS access (see `Onboarding` in `ui/App.kt`).
- The package name `com.subhashburad.expensetracker` can still change before the first Play upload; it is permanent after that.
