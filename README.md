# AttendanceQR - حضور الطلاب
  
Student attendance with QR cards: an Android app for lecturers that works offline (scan student cards, mark حاضر / متأخر / غائب /
غائب بعذر / مجاز, export QR cards and reports) and syncs both ways with a web dashboard for admins and lecturers
(subjects, sections, students, reports, warnings and charts).

**Website:** https://app.attendanceqr.workers.dev · **Android APK:** [download latest](https://github.com/ahmed-azeez/attendanceQR/releases/latest/download/AttendanceQR.apk) ([all releases](https://github.com/ahmed-azeez/attendanceQR/releases/latest))

**حضوري (offline-only app):** [download latest](https://github.com/ahmed-azeez/attendanceQR/raw/hudoori-apk/Hudoori.apk) — a separate phone-only app (one Excel file for all students, auto-split by department / stage / group); source on branch [`hudoori`](https://github.com/ahmed-azeez/attendanceQR/tree/hudoori).

### Install on the phone
1. Open the APK link above on the phone and download the file.
2. Open it and allow «تثبيت التطبيقات من مصادر غير معروفة» once when Android asks.
3. New versions install over the old one and keep the phone's data (every build is signed with the same key).

The APK is built automatically by GitHub Actions on every push to `main` (`.github/workflows/build-apk.yml`).

---

## What changed in v2.9

- Bottom bar in the header's teal gradient (white icons and labels); the selected round button stays white.
- «＋ مادة جديدة» button on the subjects page (and the empty-state «＋»), in addition to the bar's «إضافة مادة».
- v2.7–2.8.1: round selected button sunk into a notch that wraps it, one-spring transition; «إضافة مادة» and «مزامنة» are pages, not popups.

## What changed in v2.6 — bottom navigation bar

- New bottom bar with 5 tabs: المواد • تصدير QR • إضافة مادة • مزامنة • إعدادات (`NavBar.kt`).
- Look: white bar with rounded top corners on a light beige background; thin gray outline icons with small gray labels;
  the active tab's icon sits in a green (#7CB342) circle that floats above the bar in a soft concave notch; its label is bold black.
- Switch animation (~700 ms): the circle sinks into a shallow notch (half-dome), the notch + dome slide to the new tab
  (ease-in-out), then the circle rises again with a soft spring. The bar is one Canvas path; notch x-position, notch depth
  and the circle are driven by the same two animated values, so they move as one.
- «المواد» = subject list; «تصدير QR» = QR export page; «إضافة مادة» and «مزامنة» open their dialogs (the bubble returns to
  the previous page when the dialog closes); «إعدادات» = account (teacher code / sign out), sync, stage-file import, app info.
- The home header no longer has the ⋮ menu, the QR / stage-file buttons or the floating «إضافة مادة» button (all moved to the bar).
- versionCode 8 / versionName 2.6.

## What changed in v2.5

- Scanner: clean view — no top bar (attendance count / close button) and no instruction text. The «⏹ إنهاء المسح» button
  under the scanner closes it. The result of a scan appears as a small pill for 2 seconds, then disappears.
- APK is built by GitHub Actions (`.github/workflows/build-apk.yml`) on every push to `main`: the signed APK is published
  under Releases and kept on branch `apk`. Every build is signed with the same key (`app/attendanceqr.keystore`), so a new
  APK installs over the old one and keeps the phone's data.
- versionCode 7 / versionName 2.5.

## What changed in v2.4

- **Options menu (⋮) on the home screen:** «المزامنة والحساب», and «تسجيل الخروج وإدخال رمز جديد» when signed in
  (or «الدخول برمز الأستاذ» when not). Sign-out sends pending changes first; if some cannot be sent (offline) the app warns
  before discarding them. By default the teacher's subjects are removed from the phone (they stay on the server), then the
  code screen appears again.
- **Attendance status dropdown:** the status pill of every student is a ▾ menu: حاضر، متأخر، غائب، غائب بعذر، مجاز
  (tap on the row still toggles present / absent; long press still opens the student options).
- **Scanner:** same place and size; new overlay with dimmed surroundings, rounded corner brackets and an animated teal
  scanning line; the corners flash green after a successful scan.
- versionCode 6 / versionName 2.4.

## Build the APK (Android Studio)
1. Unzip, open the `AttendanceQR` folder in Android Studio (Koala or newer), let Gradle sync.
2. Build → Build App Bundle(s) / APK(s) → Build APK(s). The file is `app/build/outputs/apk/debug/app-debug.apk`.
3. Copy it to the phone and install (allow "install unknown apps" once). Updating later from the same computer keeps the data.

## What changed in v2.3 (matches web dashboard v1.5)

- **First run: teacher code.** On the first launch the app asks for the 6-character code the administrator gives the teacher
  (Lecturers page on the web). After the code, the teacher's subjects and their students appear automatically. The screen is shown
  only once; «استخدام التطبيق بدون رمز» keeps the app working on its own as before. The code can also be entered later from the
  sync bar (the sync dialog has «رمز الأستاذ» and «اسم المستخدم (للمسؤول)»).
- If the administrator renews the code, the phone is signed out and the teacher enters the new code.
- Department and stage are required when adding a subject on the phone.
- versionCode 5 / versionName 2.3.

## What changed in v2.2 (matches web dashboard v1.4)

- **Stage file (سجل الطلاب):** home button «📚 ملف طلاب المرحلة» imports one Excel/CSV file for a whole stage
  (ت - الاسم - القسم - المرحلة - المجموعة - رقم الهاتف). Students are kept in a roster and every subject is filled automatically:
  same department and stage, and the same group if the subject has one. A subject with an empty group takes every group
  of its stage; an empty department takes every department of the stage.
- **Scanning:** a roster student who belongs to another group/stage is rejected with «الطالب من مجموعة أخرى» and is never
  counted absent in this subject.
- **QR export:** home button «🔳 تصدير رموز QR» exports PDF or PNG (ZIP) for any department / stage / group.
- **Stage, department and group lists** come from the server settings (Settings → عام on the web), so more than two stages are supported.
- Roster rows sync with the server (`roster.upsert`); the first sync after upgrading does one full re-download.
- versionCode 4 / versionName 2.2.

## What changed in v2.1 (matches web dashboard v1.3)
- **Subjects (المواد) with full details.** «إضافة مادة» now has the same fields as on the web: subject name, teacher, semester, department, stage, group, classroom and planned lectures. The ✎ button on a subject edits them, and every change syncs both ways.
- **Copy a student list** from another subject when creating a new one. Student numbers stay the same, so each student keeps one QR code for all subjects.
- **Filters on the home screen:** department, stage, group and semester, plus search by name, teacher or classroom. Subjects are grouped by «القسم — المرحلة».
- **New status «مجاز» (leave).** A long press on a student opens a status menu: present, late, absent, excused, leave, or delete. «مجاز» and «غائب بعذر» do not count as absences. Unscanned students are counted as absent, the same rule as the web.
- **Rename a lecture** with «✎ إعادة تسمية». A renamed lecture shows its name on the chip, and names given on the web appear after sync.
- **Excel import** reads the web template: ت | اسم الطالب | المرحلة | القسم | المجموعة | الرقم الجامعي (اختياري).
  - The «ت» column is ignored.
  - A missing student ID is reused from the same student already on the phone, or generated (9xxxxxxx).
  - The old 2-column format (ID, name) still works.
- **Reports** (PDF, Word, Excel) show the subject details and the real status of each student: حاضر, متأخر, غائب, غائب بعذر or مجاز.

> Tip: upload a group's student list **once** (on the web or the phone), then use «نسخ قائمة الطلاب من مادة أخرى» for that group's other subjects.
> This keeps one student ID and one QR code per student.

## What changed in v2.0
- **Two-way sync** with the AttendanceQR web dashboard (Cloudflare Worker + D1): `https://app.attendanceqr.workers.dev`.
- Home screen shows a **sync bar** (online/offline, pending changes, last sync). Tap it to sign in with the same
  lecturer account used on the web, sync now, retry failed changes, or sign out.
- Works **fully offline**: every change (class, student, lecture, attendance, QR scan) is stored in a local queue
  (`queue.json`) with a unique operation id and sent automatically when the connection returns. Re-sending is safe
  (the server ignores operations it has already applied).
- Attendance conflicts are resolved by event time on the server and **every scan is kept in the attendance history**,
  so nothing is lost if the phone and the web change the same student at the same time.
- New statuses from the web (late = متأخر, excused = بعذر) are displayed; lectures locked on the web cannot be changed
  on the phone. QR codes regenerated on the web (`STU:<id>:<nonce>`) are recognised; old codes are rejected.
- Excel import now **adds new students and updates names** instead of replacing the whole list.
- Existing data from v1.0 is migrated automatically on first start and uploaded at the first sign-in.

## Build the APK
- Android Studio: open this folder → **Build > Build APK(s)** → `app/build/outputs/apk/debug/app-debug.apk`
- Terminal: `./gradlew assembleDebug` (or `gradle assembleDebug` with Gradle 8.7)
- GitHub: push this folder to a repository → **Actions > Build APK** produces the APK as an artifact.

No new libraries were added (sync uses `HttpURLConnection` + `org.json`). New permissions: `INTERNET`, `ACCESS_NETWORK_STATE`.

## Excel format
Column A = student ID, Column B = student name (header row optional). Save as .xlsx (or .csv).
QR content = "STU:<student ID>" only, so the same list gives identical QR codes for every lecturer.
The web dashboard additionally supports .xls, column mapping, e-mail/phone/group/section columns and a preview step.
