# Stock Widget privacy policy

Last updated: 2026-12-09

This policy covers the Stock Widget Android app (`io.github.sebytzr16.stockwidget`), published by sebytzr16.

Stock Widget has no accounts, no ads, no analytics and no crash reporting.

## What stays on your device

Your watchlists, holdings, transactions, recurring plans, price alerts, notes, widget configurations and settings are saved in the app's private storage. The last downloaded prices are cached there too, so the app and widgets open instantly. News lists and thumbnails are cached only to make those screens open faster.

If Android backup or device transfer is enabled, Android may copy the primary user and ledger files. The app's Android backup rules allow only those two files. On Android 9 to 11 they are included in cloud backup only when the backup transport supports client-side encryption. Android 8 ignores that condition, so on Android 8 the two files can be stored by the system backup without that guarantee. Device-to-device transfer copies the files directly between your own devices without encryption by this app. Cached prices and news are never included.

In Settings → Backup & restore, you can export your user and ledger data, including holdings and transactions, to a location you choose through Android's file picker. The location can be on-device storage or a provider you select. Manual exports omit cached prices and news and offer optional passphrase encryption. Stock Widget never saves the passphrase. A confirmed restore saves a pre-restore copy of both files in the app's private storage.

## What goes over the network

The app connects only to Yahoo Finance services to fetch:

- prices, charts and search results from `query1.finance.yahoo.com` and `query2.finance.yahoo.com`, for symbols in your watchlists, portfolio, widgets, enabled alerts and the indices strip,
- news headlines for the stock you're viewing from the same two hosts, plus Yahoo's RSS headline feed on `feeds.finance.yahoo.com`,
- exchange rates needed to total your portfolio in your home currency,
- movers and trending results for the selected region.

The personal news feed asks Yahoo for headlines for every stock you watch or hold (up to 12 symbols at a time), so those symbols are sent together when you open the feed.

The fundamentals cards also contact `fc.yahoo.com`, which returns a Yahoo cookie. The cookie and the matching crumb token are held in memory only, refreshed after an hour, never written to storage, and sent only to Yahoo hosts with the fundamentals requests.

News thumbnails are pictures from Yahoo's news data, served by `media.zenfs.com` and `s.yimg.com`. The app downloads a thumbnail only when a story with an image is shown; the image request itself contains no information about you beyond your IP address and the picture URL, and the app sends no cookies.

Yahoo receives your IP address, the requested symbols or currency pairs, search text and market-data options. The app keeps quantities, cost basis, balances, transactions, plans, notes and alert thresholds out of those requests. Opening a news headline sends its link to your browser.

## Automatic backups

If you turn on automatic backups, the app writes the same JSON as a manual export into a folder you choose through Android's file picker, once a day or once a week. Auto-backup files are named `stock-widget-backup-YYYYMMDD.json`, the last five are kept, and they are never encrypted; the setting says so.

## Sharing, retention and deletion

The developer runs no server and does not receive, collect or sell user data. Yahoo handles the requests described above under its own privacy policy at <https://legal.yahoo.com/us/en/yahoo/privacy/index.html>. All connections use HTTPS.

Your data stays on your device until you delete it in the app, clear the app's storage or uninstall the app. Copies you export, copies written to an auto-backup folder you chose, and copies held by Android backup must be deleted by you where they are stored.

## Permissions

- **Internet** and **network state**: to fetch prices, and to wait for a connection before refreshing.
- **Notifications** (Android 13+): for the alerts and reminders you set up, and only requested when you turn on alerts or create one.
- **Biometric**: only for the optional app lock. Android performs the check and tells the app whether it passed; the app never receives fingerprint or face data.
- **Run at startup**, **wake lock** and **foreground service**: added by Android's WorkManager library, which schedules the background price refresh and automatic backups.

## Children

Stock Widget is not directed at children.

## Contact

Questions about this policy can be raised at <https://github.com/sebytzr16/stock-widget/issues>.
