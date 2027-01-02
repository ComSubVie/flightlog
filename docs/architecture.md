# FlightLog Architecture

This page shows FlightLog from outside, its running parts, and the main parts inside its frontend and backend. Each Mermaid flowchart is stored here with the text. The linked source files show how each view matches the current code and runtime settings.

## System context

FlightLog is the system boundary in this view. People with the `ADMIN`, `PILOT`, and `VIEWER` roles use it in a browser. In the inspected runtime source, OpenStreetMap, Google Fonts, and the GeoSphere Austria Data Hub are the external service requests. The browser requests OpenStreetMap tiles and Google Fonts files directly, not through the backend. The backend requests active klima-v2-10min weather station locations and 10-minute weather observations, and active SYNOP hourly station locations and hourly cloud, present-weather, and visibility observations, from the public GeoSphere Austria Data Hub for the optional flight weather suggestion endpoint; the browser never calls the GeoSphere host directly, and the provider supplies the station mapping, observation values, and derived weather category that the user can overwrite before saving. An ADMIN-only **Fill missing flight weather** action on the Flights register also asks the backend to fill missing weather measurement values from that provider with sequential, rate-limited requests. It also opens a saved airfield website URL or a locally built MA-DB link only when a user follows it. The server stores and returns these values; it does not fetch the website or MA-DB data. The roles are defined in [UserRole](../backend/src/main/java/com/flightlog/backend/user/UserRole.java). The map requests tiles through [AirfieldMap](../frontend/src/features/resources/AirfieldMap.vue) and [airfieldMapGeometry](../frontend/src/features/resources/airfieldMapGeometry.ts), while [style.css](../frontend/src/style.css) imports Google Fonts. The website and MA-DB links are browser links in [ResourceListView](../frontend/src/features/resources/ResourceListView.vue) and [ResourceDetailView](../frontend/src/features/resources/ResourceDetailView.vue). The backend validates and stores these fields in [AirfieldRequest](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldRequest.java) and [AirfieldService](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldService.java). The weather suggestion uses [WeatherController](../backend/src/main/java/com/flightlog/backend/weather/WeatherController.java), [WeatherService](../backend/src/main/java/com/flightlog/backend/weather/WeatherService.java), [GeosphereWeatherClient](../backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java), [SynopWeatherClient](../backend/src/main/java/com/flightlog/backend/weather/SynopWeatherClient.java), [SynopWeatherSuggestion](../backend/src/main/java/com/flightlog/backend/weather/SynopWeatherSuggestion.java), and [WeatherSuggestionResponse](../backend/src/main/java/com/flightlog/backend/weather/WeatherSuggestionResponse.java), with settings in [application.yml](../backend/src/main/resources/application.yml). The ADMIN-only backfill endpoints use [FlightWeatherBackfillController](../backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillController.java), [FlightWeatherBackfillService](../backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillService.java), and [FlightWeatherBackfillResponse](../backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillResponse.java); `GeosphereWeatherClient` issues sequential, interval-spaced provider requests, reuses the one-hour station cache, and stops the run on a provider rate limit response. The shared [product specification](SPEC.md) also says that maps use OpenStreetMap, that FlightLog does not fetch MA-DB data, and that the GeoSphere Austria Data Hub supplies optional flight weather suggestions.

```mermaid
flowchart LR
  People["People<br/>ADMIN · PILOT · VIEWER"]
  Browser["User's browser"]
  subgraph FlightLog["FlightLog system boundary"]
    App["FlightLog web app and REST API"]
  end
  OSM["OpenStreetMap tile service"]
  Fonts["Google Fonts"]
  GeoSphere["GeoSphere Austria Data Hub"]
  Website["Saved airfield website"]
  MADB["MA-DB website"]

  People -->|use FlightLog| Browser
  Browser -->|loads the app and calls the REST API| App
  App -->|serves pages and API data| Browser
  Browser -->|requests visible map tiles directly| OSM
  Browser -->|requests font files referenced by CSS| Fonts
  App -->|requests klima-v2-10min and SYNOP stations and observations and nwp-v2-1h-1km hourly point forecasts for flight suggestions, current airfield conditions, and the 12-hour forecast| GeoSphere
  Browser -->|opens the saved URL after a user click| Website
  Browser -->|opens the local MA-DB link after a user click| MADB
```

## Containers

In Docker Compose, Nginx serves the built Vue 3 frontend and proxies `/api` requests to the Spring Boot backend. The backend container runs the `production` profile and connects to a separate `database` service that runs PostgreSQL from the `postgres:19-alpine` image and stores data in the `postgres19-data` volume. In local development, Vite serves the Vue app and proxies `/api` requests to the Spring Boot backend, which uses an in-memory H2 database. In both modes, the browser requests map tiles and font files directly, and the backend requests the GeoSphere Austria Data Hub directly for optional flight weather suggestions and the ADMIN-only missing-weather backfill. These parts match [compose.yaml](../compose.yaml), the [frontend Dockerfile](../frontend/Dockerfile), the [backend Dockerfile](../backend/Dockerfile), [nginx.conf](../frontend/nginx.conf), [vite.config.ts](../frontend/vite.config.ts), [application.yml](../backend/src/main/resources/application.yml), [application-production.yml](../backend/src/main/resources/application-production.yml), and the [backend dependencies](../backend/build.gradle).

```mermaid
flowchart LR
  Browser["User's browser"]
  OSM["OpenStreetMap tile service"]
  Fonts["Google Fonts"]
  GeoSphere["GeoSphere Austria Data Hub"]

  subgraph Compose["Docker Compose"]
    Nginx["Frontend container<br/>Nginx serves the built Vue 3 app"]
    subgraph BackendContainer["Backend container: Spring Boot REST API<br/>production profile"]
      API["REST API"]
    end
    Postgres[("Database service: PostgreSQL<br/>postgres:19-alpine<br/>postgres19-data volume")]
    API -->|JPA reads and writes| Postgres
  end

  subgraph Local["Local development"]
    Vite["Vite dev server<br/>serves Vue 3 and proxies /api"]
    subgraph LocalBackend["Spring Boot backend process"]
      LocalAPI["REST API"]
      LocalH2[("H2 in-memory database")]
      LocalAPI -->|JPA reads and writes| LocalH2
    end
  end

  Browser -->|loads app and sends /api requests| Nginx
  Nginx -->|serves app and returns API responses| Browser
  Nginx -->|proxies /api requests| API
  API -->|returns API data| Nginx
  Browser -->|loads app and sends /api requests| Vite
  Vite -->|serves app and returns API responses| Browser
  Vite -->|proxies /api requests| LocalAPI
  LocalAPI -->|returns API data| Vite
  Browser -->|requests visible tiles directly| OSM
  Browser -->|requests font files directly| Fonts
  API -->|requests klima-v2-10min and SYNOP stations and observations and nwp-v2-1h-1km hourly point forecasts for flight suggestions, current airfield conditions, and the 12-hour forecast| GeoSphere
  LocalAPI -->|requests klima-v2-10min and SYNOP stations and observations and nwp-v2-1h-1km hourly point forecasts for flight suggestions, current airfield conditions, and the 12-hour forecast| GeoSphere
```

## Frontend components

The app mounts Vue with Pinia and Vue Router, and its bootstrap loads [style.css](../frontend/src/style.css) as the global stylesheet. The router sends login and registration pages to the authentication view and sends signed-in users through the shared app layout. It checks authentication, allows every authenticated role to open the data-transfer route, the statistics route, the calendar route, the search route, and the preferences route, and restricts the user-management route and complete JSON backup access to `ADMIN`. The statistics route renders [StatisticsView.vue](../frontend/src/features/statistics/StatisticsView.vue), which uses [FlightTimeline.vue](../frontend/src/features/statistics/FlightTimeline.vue), [StatisticsBarChart.vue](../frontend/src/features/statistics/StatisticsBarChart.vue), and the shared helpers in [flightStatistics.ts](../frontend/src/features/statistics/flightStatistics.ts). The calendar route renders [CalendarView.vue](../frontend/src/features/calendar/CalendarView.vue), which uses the UTC month, grid, and flying-day helpers in [calendar.ts](../frontend/src/features/calendar/calendar.ts) and the shared page-fetching helper. The search route renders [SearchView.vue](../frontend/src/features/search/SearchView.vue), which reads the route query, calls the search operation through the API service, and renders grouped result links; the shared layout also hosts the navigation `Search` link and the desktop topbar Global search form. The preferences route renders [PreferencesView.vue](../frontend/src/features/preferences/PreferencesView.vue), which reads and saves the authenticated user's theme and timezone through [the preferences store](../frontend/src/stores/preferences.ts). The store uses [theme.ts](../frontend/src/theme.ts) to resolve `LIGHT`, `DARK`, and `SYSTEM`, applies the resolved theme as the root document theme attribute, follows live `prefers-color-scheme` changes for `SYSTEM`, and keeps the defaults `SYSTEM` and `UTC`. [main.ts](../frontend/src/main.ts) applies the system theme before the first route renders, and [AppLayout.vue](../frontend/src/layouts/AppLayout.vue) loads preferences for an authenticated session, applies the stored theme, and resets preferences and the system theme on unmount. The dashboard and shared resource views call the API service, which uses the HTTP client to make `/api` requests. The authentication store saves the session in browser `localStorage`, and the HTTP client reads the saved bearer token there for API calls. The resource views render [AirfieldMap](../frontend/src/features/resources/AirfieldMap.vue) for airfield list and detail pages; [airfieldMapGeometry](../frontend/src/features/resources/airfieldMapGeometry.ts) calculates visible tiles that the browser requests directly from OpenStreetMap. The browser also opens saved website and MA-DB links after a user click. The flight creation form and **Edit flight** dialog request optional weather suggestions through [weatherSuggestion.ts](../frontend/src/features/flights/weatherSuggestion.ts) in [ResourceEditor.vue](../frontend/src/features/resources/ResourceEditor.vue) and [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue), using the backend suggestion endpoint rather than calling the provider directly. The Flights register also hosts the ADMIN-only **Fill missing flight weather** action through [weatherBackfill.ts](../frontend/src/features/flights/weatherBackfill.ts) in [ResourceListView.vue](../frontend/src/features/resources/ResourceListView.vue), which previews the missing count and confirms one backend backfill request without calling the provider directly. The Pilots, Models, Airfields, Flights, and Batteries register toolbars and the Statistics filter area share [SavedViewsControl.vue](../frontend/src/features/savedViews/SavedViewsControl.vue), which uses [savedViews.ts](../frontend/src/features/savedViews/savedViews.ts) to map view kinds and allowed filter keys, cache loaded saved views by user and kind, replace the route query on apply, and stay hidden in the battery Health and airfield Map views. See [main.ts](../frontend/src/main.ts), [App.vue](../frontend/src/App.vue), [the router](../frontend/src/router/index.ts), [AppLayout.vue](../frontend/src/layouts/AppLayout.vue), [AuthView.vue](../frontend/src/features/auth/AuthView.vue), [DashboardView.vue](../frontend/src/features/dashboard/DashboardView.vue), [UserManagementView.vue](../frontend/src/features/users/UserManagementView.vue), [DataTransferView.vue](../frontend/src/features/dataTransfer/DataTransferView.vue), [PreferencesView.vue](../frontend/src/features/preferences/PreferencesView.vue), [the authentication store](../frontend/src/stores/auth.ts), [the preferences store](../frontend/src/stores/preferences.ts), [theme.ts](../frontend/src/theme.ts), [the API service](../frontend/src/services/flightlogApi.ts), and [the HTTP client](../frontend/src/api/client.ts). The browser links and direct map and font requests are in [ResourceListView.vue](../frontend/src/features/resources/ResourceListView.vue), [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue), [AirfieldMap.vue](../frontend/src/features/resources/AirfieldMap.vue), and [style.css](../frontend/src/style.css).

```mermaid
flowchart LR
  Bootstrap["Vue setup<br/>main.ts"]
  App["App.vue<br/>root view"]
  Router["Vue Router<br/>routes and access checks"]
  AuthView["Authentication view<br/>login and registration"]
  Layout["App layout<br/>navigation and page shell"]
  Dashboard["Dashboard"]
  Statistics["Statistics view<br/>filters, charts, and rankings"]
  Calendar["Calendar view<br/>UTC month grid and flying days"]
  SearchView["Search view<br/>grouped global search results"]
  Preferences["Preferences view<br/>theme and timezone form"]
  Resources["Shared resource list and detail views<br/>pilots, models, airfields, flights, batteries"]
  AdminViews["User management and data transfer"]
  AuthStore["Pinia authentication store<br/>session, user, and role"]
  PrefsStore["Pinia preferences store<br/>theme and timezone state"]
  Theme["Theme helper<br/>resolved theme and system media query"]
  LocalStorage[("Browser localStorage")]
  APIService["FlightLog API service"]
  Client["HTTP client<br/>fetch and bearer token"]
  Backend["Spring Boot REST API"]
  Map["Airfield map and tile code"]
  Styles["Global stylesheet"]
  OSM["OpenStreetMap tile service"]
  Fonts["Google Fonts"]
  Website["Saved airfield website"]
  MADB["MA-DB website"]

  Bootstrap -->|mounts app with Pinia and router| App
  Bootstrap -->|loads global stylesheet| Styles
  Bootstrap -->|applies system theme before mount| Theme
  App -->|renders routed content| Router
  Router -->|restores session and checks access| AuthStore
  Router -->|opens public login or registration routes| AuthView
  Router -->|opens signed-in routes| Layout
  Layout -->|shows overview route| Dashboard
  Layout -->|shows statistics route| Statistics
  Layout -->|shows calendar route| Calendar
  Layout -->|shows search route| SearchView
  Layout -->|shows preferences route| Preferences
  Layout -->|shows resource routes| Resources
  Layout -->|shows user management to ADMIN and data transfer to signed-in roles| AdminViews
  Layout -->|loads preferences and applies theme| PrefsStore
  AuthView -->|signs in or registers| AuthStore
  AuthStore -->|reads saved session| LocalStorage
  AuthStore -->|saves or clears session| LocalStorage
  Client -->|reads saved bearer token| LocalStorage
  AuthStore -->|sends login and registration calls| APIService
  Dashboard -->|loads dashboard data| APIService
  Statistics -->|loads flight statistics| APIService
  Calendar -->|loads flying-day summaries| APIService
  SearchView -->|loads readable search results| APIService
  Preferences -->|loads and saves preferences| PrefsStore
  PrefsStore -->|loads and saves preferences| APIService
  PrefsStore -->|applies resolved theme| Theme
  Resources -->|loads and changes records| APIService
  Resources -->|renders AirfieldMap on airfield views| Map
  AdminViews -->|loads and changes admin data| APIService
  APIService -->|uses shared request methods| Client
  Client -->|sends /api requests from the browser| Backend
  Map -->|browser requests visible tiles directly| OSM
  Styles -->|browser requests imported fonts directly| Fonts
  Resources -->|browser opens saved URL after a user click| Website
  Resources -->|browser opens local reference after a user click| MADB
```

## Backend components

The Spring Boot backend handles REST requests. Its security filter checks bearer tokens before protected requests reach feature controllers. Controllers handle HTTP, services hold business rules and access checks, and repositories read and write data, as set out in the [backend guidelines](../backend/DEV-GUIDELINES.md). The authentication controller and service handle login and registration. Feature controllers and services handle the flight-log records. The configured application database is PostgreSQL for the Docker Compose `production` profile and in-memory H2 for local development and tests. [application.yml](../backend/src/main/resources/application.yml) and [application-production.yml](../backend/src/main/resources/application-production.yml) configure these settings, and the [backend dependencies](../backend/build.gradle) include both database drivers. The security flow is implemented in [SecurityConfiguration](../backend/src/main/java/com/flightlog/backend/security/SecurityConfiguration.java), [JwtAuthenticationFilter](../backend/src/main/java/com/flightlog/backend/security/JwtAuthenticationFilter.java), [JwtService](../backend/src/main/java/com/flightlog/backend/security/JwtService.java), and [AccessPolicy](../backend/src/main/java/com/flightlog/backend/security/AccessPolicy.java). Examples of the controller, service, and repository layers are [AuthController](../backend/src/main/java/com/flightlog/backend/auth/AuthController.java), [AuthService](../backend/src/main/java/com/flightlog/backend/auth/AuthService.java), [AirfieldController](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldController.java), [AirfieldService](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldService.java), [AirfieldRepository](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldRepository.java), [FlightController](../backend/src/main/java/com/flightlog/backend/flight/FlightController.java), [FlightService](../backend/src/main/java/com/flightlog/backend/flight/FlightService.java), [FlightStatisticsController](../backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsController.java), and [FlightStatisticsService](../backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsService.java). The read-only weather suggestion endpoint uses [WeatherController](../backend/src/main/java/com/flightlog/backend/weather/WeatherController.java) and [WeatherService](../backend/src/main/java/com/flightlog/backend/weather/WeatherService.java); [GeosphereWeatherClient](../backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java) and [SynopWeatherClient](../backend/src/main/java/com/flightlog/backend/weather/SynopWeatherClient.java) make the bounded outbound requests to the GeoSphere Austria Data Hub with Java `HttpClient` and cache successful station lists for one hour. The ADMIN-only backfill endpoints extend that backend provider path with sequential, rate-limited requests and stop on a provider rate limit response. The read-only global search endpoint uses [SearchController](../backend/src/main/java/com/flightlog/backend/search/SearchController.java) and [SearchService](../backend/src/main/java/com/flightlog/backend/search/SearchService.java), with [SearchResponse](../backend/src/main/java/com/flightlog/backend/search/SearchResponse.java) and [SearchResultResponse](../backend/src/main/java/com/flightlog/backend/search/SearchResultResponse.java). Private saved views use [SavedViewController](../backend/src/main/java/com/flightlog/backend/savedview/SavedViewController.java), [SavedViewService](../backend/src/main/java/com/flightlog/backend/savedview/SavedViewService.java), [SavedViewRepository](../backend/src/main/java/com/flightlog/backend/savedview/SavedViewRepository.java), and [SavedView](../backend/src/main/java/com/flightlog/backend/savedview/SavedView.java), backed by the `saved_views` table from [V14__add_saved_views.sql](../backend/src/main/resources/db/migration/V14__add_saved_views.sql), whose owner foreign key cascades on user deletion. Private user preferences use [UserPreferencesController](../backend/src/main/java/com/flightlog/backend/preference/UserPreferencesController.java), [UserPreferenceService](../backend/src/main/java/com/flightlog/backend/preference/UserPreferenceService.java), [UserPreferenceRepository](../backend/src/main/java/com/flightlog/backend/preference/UserPreferenceRepository.java), and [UserPreference](../backend/src/main/java/com/flightlog/backend/preference/UserPreference.java), backed by the `user_preferences` table from [V15__add_user_preferences.sql](../backend/src/main/resources/db/migration/V15__add_user_preferences.sql), whose user foreign key cascades on user deletion. `UserPreferenceService` supplies the authenticated caller's `ZoneId` to `FlightStatisticsService`, `PilotStatisticsService`, `ModelStatisticsService`, and `PilotService`, so statistics time buckets and pilot `lastFlightDate` values follow the preferred timezone while flight-day grouping, the UTC calendar, and explicit `fromDate` and `toDate` bounds stay UTC.

```mermaid
flowchart LR
  Browser["Browser API calls"]
  Database[("Application database<br/>PostgreSQL for the Compose production profile<br/>in-memory H2 for local development and tests")]
  GeoSphere["GeoSphere Austria Data Hub"]
  subgraph Backend["Spring Boot backend"]
    Security["Security filter chain<br/>security config and JWT filter"]
    JWT["JWT service"]
    AuthController["Authentication controller"]
    FeatureControllers["Feature controllers<br/>users, pilots, models, airfields, flights,<br/>batteries, maintenance, comments, transfers,<br/>statistics, weather, search"]
    AuthService["Authentication service"]
    FeatureServices["Feature services and AccessPolicy<br/>business rules, access checks, and search"]
    Preferences["Preference controller, service, and repository<br/>theme and timezone preferences"]
    WeatherClient["GeosphereWeatherClient<br/>Java HttpClient"]
    ForecastClient["GeosphereForecastClient<br/>Java HttpClient"]
    Repositories["Spring Data JPA repositories<br/>user, preference, and feature data"]

    Browser -->|sends REST request| Security
    Security -->|checks bearer token when present| JWT
    JWT -->|returns token result| Security
    Security -->|routes login and registration| AuthController
    Security -->|routes protected API requests| FeatureControllers
    Security -->|routes preference API requests| Preferences
    AuthController -->|calls authentication logic| AuthService
    AuthService -->|loads and saves user accounts| Repositories
    AuthService -->|creates signed tokens| JWT
    Preferences -->|reads and writes preference rows| Repositories
    FeatureControllers -->|calls feature logic| FeatureServices
    FeatureServices -->|reads caller preferences for timezone-derived statistics| Preferences
    FeatureServices -->|reads and writes records| Repositories
    FeatureServices -->|requests weather suggestion| WeatherClient
    FeatureServices -->|requests airfield conditions and forecast| ForecastClient
    WeatherClient -->|requests klima-v2-10min stations and observations and SYNOP hourly stations and observations| GeoSphere
    ForecastClient -->|requests nwp-v2-1h-1km hourly point forecasts| GeoSphere
    Security -->|checks user account and session| Repositories
    Repositories -->|runs JPA queries| Database
    AuthController -->|returns login or registration data| Security
    FeatureControllers -->|returns API data| Security
    Security -->|sends API response| Browser
  end
```
