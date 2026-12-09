# Google Play submission guide

Copy-paste steps for the owner, in the order Play Console asks for them. Nothing here can be
done from the repository.

## a. Account

- A personal Play Console account created after 2023-11-13 needs a closed test with at least
  12 testers opted in for 14 continuous days before you can apply for production.
- Google requires an organization account with a D-U-N-S number for apps that provide financial
  services such as stock trading. Stock Widget only tracks holdings and prices; it has no trading.
  A personal account looks acceptable, but Google makes the final decision.

## b. Data rights (main open risk)

The app uses Yahoo Finance's undocumented endpoints. Yahoo's terms restrict automated access and
redistribution, so a takedown or rejection is possible. The options are written permission from
Yahoo, a licensed data provider, or the owner accepting the risk. See
[docs/PROVIDER_TERMS.md](PROVIDER_TERMS.md).

## c. Create the app

- App name: `Stock Widget`
- Default language: `en-US`
- App or game: `App`
- Free or paid: `Free`. A free app cannot become paid later.

## d. Signing

Run the **Play bundle** workflow (Actions → Play bundle → Run workflow), then download the
`play-bundle` artifact and take `app-release.aab`.

Choose one signing path before the first upload:

- **Let Google generate the app signing key.** Copies installed from GitHub can then no longer
  update to the Play version, so users must uninstall first. Tell them to export a backup first.
- **Provide the existing key** through Play's "use a different key" flow. Both the GitHub and Play
  channels can then update each other. This is the recommended choice.

This decision cannot easily be changed later.

## e. App content answers

- Privacy policy URL:
  `https://github.com/sebytzr16/stock-widget/blob/main/PRIVACY.md`
- Ads: `No`
- App access: all features are available without a login.
- Content rating: utility, no objectionable content.
- Target audience: 18 and over.
- News app: `No`; headlines are a secondary feature.
- Government app: `No`.
- Health: `No`.
- Financial features: tick "Stock trading and portfolio management" (tracking only, no trade
  execution).
- Countries: India asks apps in this category for SEBI registration details. Leave India out
  unless Play Console confirms a tracking-only app is exempt.
- Data safety: use the draft answers and reasoning in
  [docs/RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md). Symbols and search text are sent to Yahoo.
  Confirm whether to declare "App activity, In-app search history / Other actions". The
  conservative choice is to declare them, encrypted in transit, purpose app functionality.

## f. Store listing

The `fastlane/metadata/android/en-US/` folder maps to these fields:

| Play field | File |
| --- | --- |
| App name | `title.txt` |
| Short description | `short_description.txt` |
| Full description | `full_description.txt` |
| Release notes | `changelogs/6.txt` |
| App icon | `images/icon.png` |
| Feature graphic | `images/featureGraphic.png` |
| Phone screenshots | `images/phoneScreenshots/1.png` to `8.png` |

- Category: Finance.
- Phone screenshots: Play accepts at most 8 and there are 9. Drop
  `images/phoneScreenshots/9.png`, the light search screen with the keyboard open. It shows the
  least and the keyboard covers half the frame; upload 1 to 8.
- Contact email: the owner must supply it in Play Console. It becomes public.

## g. Release order

1. Internal test.
2. Closed test.
3. Production application.

Target API 36 is already met.
