# Firmly backend (CEIDG proxy)

The app no longer talks to CEIDG directly. It calls this backend (`:server`), which holds the
CEIDG token, so the token is never in the APK.

```
App ──HTTPS + X-Firebase-AppCheck──► Caddy ──► Ktor :server ──Bearer CEIDG_TOKEN──► dane.biznes.gov.pl
```

The backend:

- accepts only requests from the genuine app (Firebase App Check),
- passes only known CEIDG parameters with sane values (`/v1/firmy`, `/v1/firma`, same JSON as CEIDG v3),
- caches answers in memory: search 15 min, details 6 h. Older entries are kept up to 2 h / 48 h
  and served only when CEIDG cannot be asked,
- keeps all users within CEIDG's limit for one token (50 calls / 3 min, 1000 / h): its own budget
  is 45 / 950, identical concurrent queries share one call, and each client gets 30 requests/min,
- logs paths only, never query strings (they hold NIPs and names).

| Response | Meaning |
|---|---|
| 200 / 204 | CEIDG data (204 = no results). Header `X-Cache: HIT`, `MISS` or `STALE` |
| 400 | Unknown parameter or invalid value |
| 401 | Missing or invalid App Check token |
| 429 + `Retry-After` | Budget used up (or per-client limit) and nothing cached |
| 503 | CEIDG is down and nothing cached |
| 502 | CEIDG rejected our token: check `CEIDG_TOKEN` and the server log |

## Run locally

```bash
CEIDG_TOKEN=<token> APPCHECK_ENFORCE=false sh ./gradlew :server:run
```

The debug build of the app uses `http://10.0.2.2:8080/v1/`, which is the host machine as seen from the
Android emulator. For a phone on the same Wi-Fi, set `API_BASE_URL_DEBUG=http://<your Mac's IP>:8080/v1/`
in `local.properties`.

```bash
curl -i "localhost:8080/v1/firmy?nazwa=piekarnia&status=AKTYWNY"
```

Run it twice: the second answer has `X-Cache: HIT`. Server tests: `sh ./gradlew :server:test`.

## One-time setup

### 1. Application ID

Google Play does not accept `com.example.*`, and App Check identifies the app by its package. Before
setting up Firebase, change `applicationId` in `app/build.gradle.kts` to your own, e.g. `pl.yourdomain.firmly`.
`namespace` can stay.

### 2. Firebase App Check

1. In the [Firebase console](https://console.firebase.google.com/), create a project and add an Android app
   with that application ID. Download `google-services.json` into `app/` (it is gitignored). The build
   picks it up automatically.
2. App Check → Apps → register the app with **Play Integrity**. This needs the SHA-256 of the app signing
   key (Play Console → Setup → App integrity).
3. For debug builds, run the app once and find this line in logcat:
   `Enter this debug secret into the allow list in the Firebase Console for your project: …`.
   Add the secret under App Check → Apps → ⋮ → Manage debug tokens.
4. Note the **project number** (Project settings → General) and the **App ID** (`1:…:android:…`) for the
   server's `.env`.

### 3. VPS

Any small Linux VPS works (1 vCPU, 1 GB RAM). For Ubuntu:

1. Log in with an SSH key and disable password login (`PasswordAuthentication no` in `/etc/ssh/sshd_config`).
2. Set up the firewall: `ufw allow OpenSSH && ufw allow 80 && ufw allow 443 && ufw enable`.
3. Turn on automatic security updates: `apt install unattended-upgrades`.
4. Install Docker Engine with the compose plugin
   ([instructions](https://docs.docker.com/engine/install/ubuntu/)), and add your user to the `docker` group.
5. Add a DNS **A** record for `api.<your domain>` pointing at the VPS IP.
6. On the VPS, create `~/firmly/deploy/.env` from [`.env.example`](.env.example), fill it in, and run
   `chmod 600 ~/firmly/deploy/.env`.

## Deploy

```bash
sh deploy/deploy.sh user@your-vps
```

The script runs the server tests, builds the server, copies it with the compose files to `~/firmly`, and
runs `docker compose up -d --build`. Caddy gets the HTTPS certificate on the first start.

To check it:

```bash
curl https://api.<your domain>/health
```

```bash
ssh user@your-vps 'cd firmly/deploy && docker compose logs --tail 100 firmly-api'
```

Without a valid App Check header the API answers `401`, which is the expected result.

## Before the first release: switch the token

The current CEIDG token was built into earlier APKs (`BuildConfig.API_KEY`), so treat it as exposed.

1. Set the release URL: `API_BASE_URL_RELEASE=https://api.<your domain>/v1/` in `local.properties`, or change
   the default in `app/build.gradle.kts`.
2. Request a **new** CEIDG token and put it only into `~/firmly/deploy/.env` on the VPS (`CEIDG_TOKEN=`).
   Then run `docker compose up -d` in `~/firmly/deploy`, and stop using the old token.
3. Remove `API_KEY` from `local.properties`. The app no longer reads it.
4. Check the release APK. Both counts must be `0`:

   ```bash
   unzip -p app/build/outputs/apk/release/app-release.apk 'classes*.dex' | LC_ALL=C grep -a -c "dane.biznes.gov.pl"
   ```

   Repeat with a fragment of the old token in place of `dane.biznes.gov.pl`.

## Personal data

CEIDG entries of sole traders are personal data. The backend keeps them only in memory (cache), and
neither the backend nor Caddy logs query strings. Mention the backend in the app's privacy policy as
the place that fetches CEIDG data on the user's behalf.
