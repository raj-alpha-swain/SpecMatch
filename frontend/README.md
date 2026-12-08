# SpecMatch web (Angular 22)

```bash
npm install
npm start          # http://localhost:4200, proxies /api and /socket.io (proxy.conf.json)
npm test           # Vitest unit tests (ng test)
npm run build      # production build -> dist/specmatch-web
```

Structure:

```
src/app/
  core/        singletons: auth (service, interceptor, guards), http (error interceptor, ProblemDetail parsing),
               realtime (Socket.IO), notifications, models
  shared/      reusable UI: icon, modal (<dialog>), toast, skeleton, avatar, field-error
  layout/      shell (sidebar + topbar), notification bell
  features/    lazy-loaded pages: auth (login, register), dashboard, team
```

Conventions: standalone components, signals for state, `OnPush` everywhere, functional interceptors/guards,
Reactive Forms, built-in control flow (`@if`, `@for`), CSS-variable design tokens in `src/styles.scss`.
