<p align="center">
  <img src="docs/logo.svg" alt="Apply Next logo" width="120">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/platform-Android%208%2B-0B0D0E.svg" alt="Android 8 or newer">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF.svg" alt="Kotlin and Jetpack Compose">
  <img src="https://img.shields.io/badge/size-about%204%20MB-4E9A8E.svg" alt="About 4 MB">
</p>

---

# Apply Next

**Only the government jobs you can actually apply for.**

Apply Next is an Android app for government job seekers in India. Tell it your age, qualification, category and home
state once. It reads new notifications, keeps the ones you are eligible for, explains why, and alerts you before the
last date. No account, no server, no ads: your details stay on your phone.

**[⬇ Download the APK](https://github.com/pvcube66/apply-next/releases/latest)** · **[Screenshots](#-screenshots)** · **[Quick start](#-quick-start)** · **[How it decides](#-how-it-decides)** · **[Limits](#-limits)**

---

## 📸 Screenshots

<table>
  <tr>
    <td width="25%" align="center" valign="top"><img src="docs/screenshots/welcome.webp" width="100%" alt="Welcome screen"><br><sub><b>Welcome</b></sub></td>
    <td width="25%" align="center" valign="top"><img src="docs/screenshots/setup.webp" width="100%" alt="About you form"><br><sub><b>About you</b> — asked once</sub></td>
    <td width="25%" align="center" valign="top"><img src="docs/screenshots/jobs.webp" width="100%" alt="List of matching jobs"><br><sub><b>Your jobs</b> — closing ones first</sub></td>
    <td width="25%" align="center" valign="top"><img src="docs/screenshots/job.webp" width="100%" alt="One job in detail"><br><sub><b>One job</b> — facts, roles, notice</sub></td>
  </tr>
</table>

## 🚀 Quick start

**Just want the app?** Download the APK from [Releases](https://github.com/pvcube66/apply-next/releases/latest) and open it on your phone.

To build it yourself you need JDK 17 and the Android SDK (platform 36).

```bash
git clone https://github.com/pvcube66/apply-next.git
cd apply-next/android
SEED=1 ./gradlew testReleaseUnitTest   # optional: pack today's job list into the app
./gradlew assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

Without the optional step the app downloads the list on first launch, which takes a few minutes.

## 🎯 Made for you

- **Any qualification**: 10th, 12th, ITI, diploma, graduate or postgraduate
- **Any stream**: B.E./B.Tech, B.Sc, B.Com, B.A, BCA, BBA, LLB, MBBS, B.Pharm, Nursing, B.Ed, with your branch
- **Your category**: age relaxation for OBC-NCL, SC and ST
- **Your state**: local state jobs are read too, and other states' jobs are flagged

## 🔎 How it decides

Every role in a notification ends up as one of:

| Result | Meaning |
| --- | --- |
| **For you** | The post states its rules and you meet them |
| **Check once** | Something is unclear, or depends on a detail the app does not know |
| **Rejected** | A stated rule is not met, with the reason |

Apprenticeships and internships are left out. Contract jobs are shown with a label.

## 🧰 What else is inside

- **Several degrees or branches**: pick every one you have; a job counts if any of them fits
- **Why, on every role**: the line of the post that decided it, and a button to move the job if the app is wrong
- **Alerts** for new jobs and closing last dates, checked about every 30 minutes
- **Official notice**: download the PDF, read it in the app, jump to syllabus and exam centres (Android 15+)
- **My list**: mark jobs as Interested, Preparing or Applied, and keep notes
- **Get ready**: document checklist, and a photo and signature resizer for application forms

## 🛠️ Tech stack

Kotlin, Jetpack Compose, WorkManager. The job rules are plain Kotlin in
[`android/app/src/main/java/app/applynext/core/`](android/app/src/main/java/app/applynext/core/), with tests beside them.

## ⚠️ Limits

- Jobs come from [indgovtjobs.in](https://www.indgovtjobs.in) and [freejobalert.com](https://www.freejobalert.com).
  This project is not connected to either, or to any government body.
- It reads blog posts, not official rules, so it can be wrong in both directions.
  **Always confirm in the official notification**, and look through "Rejected" now and then.
- It reads both sites in full, but neither lists every government job. District jobs and other states' own jobs from the
  second site are left out; central institutes such as IITs, NITs and AIIMS are kept wherever they are.
- The first full read opens over a thousand job pages (about 60 MB), so use Wi-Fi. After that only new jobs are read.
- The rules have been tried most on engineering graduates. Other qualifications, especially 10th to diploma,
  are newer and more cautious. Please report wrong results.

## Contributing

Issues and pull requests are welcome. For a wrong result, include the job's link, your qualification
(no personal details needed) and what you expected.

## 🙏 Acknowledgements

Photos from Wikimedia Commons, credited in [credits.txt](android/app/src/main/assets/credits.txt).
Font: Onest (SIL Open Font License).
