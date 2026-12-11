Firmly App
==================

This is the repository for my first app for Android system. It is a side project created for the purpose of learning. Firmly is entirely built with Kotlin and Jetpack Compose. I tried to apply best practices and draw from examples such as **[Jetpack Compose Samples](https://github.com/android/compose-samples)** or **[some projects form Philipp Lackner repository](https://github.com/philipplackner?tab=repositories).**

The project is not finished yet, there are many places that can be improved, but I have delivered the MVP version and I am starting with something new, that will allow me to learn more things from the world of Android.

# Features
Firmly is integrated with the **[CEIDG WEB API](https://dane.biznes.gov.pl/pl/portal/034872)** and allows the user to search, store and manage information about contractors. The app also stores recently visited but not saved contractors, and user can configure in settings how many recently visited contractors should be saved.

## Backend
The app does not call CEIDG directly. Requests go through a small Ktor backend (`server/`) that holds the CEIDG token, checks Firebase App Check, caches answers and keeps all users within CEIDG's rate limits. How to run and deploy it: **[deploy/README.md](deploy/README.md)**.

## Screenshots

![Screenshot showing home_screen](docs/images/firmly_main.png "Screenshot showing home screen screen")
![Screenshot showing contractors_saved_list_screen](docs/images/firmly_contractors_saved_list.png "Screenshot showing contractors saved list screen")
![Screenshot showing contractors_saved_detail_screen](docs/images/firmly_contractors_saved_detail.png "Screenshot contractors saved detail screen")
![Screenshot showing contractors_visited_detail_screen](docs/images/firmly_contractors_visited_detail.png "Screenshot contractors visited detail screen")
![Screenshot showing search_form screen](docs/images/firmly_search_form.png "Screenshot showing search form screen")
![Screenshot showing search_list screen](docs/images/firmly_search_list.png "Screenshot showing search list screen")
![Screenshot showing search_detail screen](docs/images/firmly_search_detail.png "Screenshot showing search detail screen")
![Screenshot showing settings screen](docs/images/firmly_settings.png "Screenshot showing settings screen")
