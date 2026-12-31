# Recipe Reader (Android)

Give it a link to a recipe page and it shows just the recipe: no life story, pop-ups or ads.

## Install on your phone

1. On your Android phone, open
   **https://github.com/Ajg720057/Chase/releases/tag/recipe-reader-latest**
2. Tap **RecipeReader.apk** to download it, then open the download.
3. If Android asks, allow your browser to "install unknown apps", then tap **Install**.

Every push to `recipe-reader-app/` rebuilds the APK and replaces the file on that release.
New builds install over the old one and keep your saved recipes.

## How to use it

- **From your browser:** on a recipe page, tap **Share → Recipe Reader**.
- **Or paste a link:** open the app, tap the paste button in the box, then **Get the recipe**.

If a site blocks the quick download (many big recipe sites do), the page opens in a built-in
browser window and the recipe is read from it as soon as it loads. If the site shows a cookie or
"are you human" prompt there, tap through it.

## What you get

- The recipe's photo, prep / cook / total time, and servings.
- **Servings − / +** scales every ingredient amount (and the amounts shown in the steps).
- **Ingredients** you can tick off as you get them out.
- **Clearer steps** (switch to **Original** to see the site's wording):
  - long steps split into one action each;
  - filler ("simply", "you'll want to", "see notes above", "enjoy!") removed;
  - times, temperatures and heat levels in **bold**;
  - under each step, the ingredients and amounts it uses, so you don't have to scroll back up.
- Tap a step to mark it done.
- ☀ keeps the screen on while you cook.
- 🔖 saves the recipe so it opens again later, even without internet. Saved recipes are listed
  on the home screen.
- Share sends the recipe as text (ingredients and steps) to a message, email or notes.
- A link at the bottom opens the original page.

It works with sites that publish their recipe details in the standard format search engines use,
which most recipe sites and food blogs do.

## Building locally

This project needs JDK 17 and the Android SDK (API 35):

```
cd recipe-reader-app
./gradlew assembleRelease
```
