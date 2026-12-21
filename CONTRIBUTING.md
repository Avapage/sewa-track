# Contributing to SewaTrack

Thanks for helping. Issues, ideas, and pull requests are welcome.

## Report a bug
Use the bug report template. Include your Android version, app version
(Settings shows it), what you did, what happened, and what you expected.
A screenshot helps a lot.

## Suggest a feature
Use the feature request template. Describe the rental-business problem first,
then the feature you imagine.

## Pull requests
1. Fork and branch from `main`.
2. Keep changes focused. One fix or feature per PR.
3. Run unit tests: `./gradlew :app:testReleaseUnitTest`
4. Never commit secrets, keystores, sync keys, or PINs.
5. Match the existing style: Kotlin, Jetpack Compose, short UI labels.

## Ground rules
- Data safety first. A change that can hide or lose customer data needs a
  test and a clear explanation.
- Employee role limits are enforced on the server too, not only in the UI.
- The formal financial report lives in the PDF. The in-app dashboard stays
  simple.
