# Limits on iOS

- **Opening `github.com` links:** iOS only lets apps intercept Universal Links for domains they own, so tapping a `github.com` link
  won't open directly in the app. You can still deep-link into the app (for instance, with an Apple Shortcut) by replacing `https` with
  `bettergithub` (e.g. `bettergithub://github.com/owner/repo`).
- **Notifications:** iOS schedules background refresh on its own cadence, so new notification alerts may arrive with a delay.
- **Widgets:** They show what the app loaded last, which it does when you open or leave it and whenever iOS refreshes it in the
  background. When sideloading, keep the app extension if the tool asks whether to remove it.
