# Share Predictor (Android)

Live NSE/BSE prices from Yahoo Finance, plus a forecast for the next 5–30 trading days:
- Expected price and a 95% likely range (Holt smoothing + 60-day trend regression on log prices)
- Chart: history (blue), forecast (orange dashed), range (shaded)
- 20/50/200-day averages, RSI(14), volatility, and a Bullish/Neutral/Bearish outlook
- Back-test: how often the model got the direction right on this share's own past

Symbols: RELIANCE, TCS, INFY… (choose NSE or BSE), or NIFTY, SENSEX, BANKNIFTY, NIFTYIT.

## Get the APK (no PC needed)
1. Create a free GitHub account and a new repository.
2. Upload all the files from this zip, keeping the folders (including `.github/workflows/build.yml`).
3. Open the repo's **Actions** tab. The "Build APK" job runs on its own (~5 min).
4. Open the finished run and download **SharePredictor-apk** (a zip holding `app-debug.apk`).
5. On your phone, open the APK and allow "Install unknown apps" when asked.

## Or build on a PC
Open the folder in Android Studio and press Run, or run `gradle assembleDebug`.

Not investment advice. Past prices can't foresee news, results or market shocks.
