# RideShare cloud service

The live API is at https://rideshare-api-production-66bca3d7.up.railway.app. A GET to /api/health checks the MySQL connection and returns HTTP 200 with status UP when ready. Use wss for /ws/rides/{id}/location. Only the web service needs a public domain.

The cloud profile reads MYSQLHOST, MYSQLPORT, MYSQLDATABASE, MYSQLUSER and MYSQLPASSWORD from Railway's MySQL service. Set SPRING_PROFILES_ACTIVE=cloud and PORT=8080. Set JWT_SECRET privately to a stable, independently generated random value of at least 32 bytes. Keep all credentials out of Git and the Android app.

The initial Railway deployment uses the official Maven Java 17 image and builds the public source archive pinned at 690f7ec572d6235996dc0114543d805e181c2dfe. Later pushes do not automatically update that deployment. For a new version, update the archive commit in the service start command and redeploy. If switching to a GitHub source, remove the custom Maven start command so the Dockerfile entry point runs instead.

Run tests locally with ./mvnw test. The default test configuration uses H2. For the local persistent demo on Windows run Start-Demo.ps1. Keep the demo profile off public hosts.

## OTP behavior

The optional SMS test sends the registered phone number and a six-digit login code to Textbelt with its free key. It has a shared daily quota of one message. Local ten-digit mobile numbers use India (+91). Other numbers must include the country prefix. A client can still use password login, so this demo is not mandatory two-factor authentication.

POST /api/auth/login with phone, password and sms=true returns a challenge after the provider accepts a message. Repeat the same request to resend after 300 seconds. POST /api/auth/verify takes challengeId and otp as strings. A login code expires after five minutes, five failed attempts or successful use.

Both phones must use v1.2 or newer. When a driver is assigned, only the rider receives startOtp. After confirming arrival, the driver submits a JSON body containing otp as a six-digit string with PATCH /api/rides/{id}/status?target=IN_PROGRESS. Five failed attempts pause verification for one minute. The code stops working after the ride starts or ends.
