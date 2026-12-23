# Tiffin Hub client demo

This is an isolated preview with a React site and Spring Boot API served together. The database is in memory. All guests share the same sample stores. Use fictitious information only. The demo includes platform admin access for anyone with the outer password. Never use real payment proof, real addresses, business credentials or real customer data. Do not send actual payments or WhatsApp messages.

## Deploy on Render

1. Create a private repository at https://github.com/new and upload the extracted contents using the browser. Dockerfile, README.md, backend and frontend should appear at the top level. Keep the folders intact.
2. At https://dashboard.render.com choose New → Web Service, link GitHub and select the private repository. Choose Docker and Free. Leave Root Directory blank. Use ./Dockerfile and the default Docker start command.
3. Set the environment variable DEMO_PASSWORD to a unique random password with at least 16 ASCII letters and numbers. Do not put it in the repository. Set Health Check Path to /healthz in Advanced. Do not set a custom port or override the Spring profile.
4. Deploy. The first build can take several minutes. Open the HTTPS address shown by Render. Sign in at the browser prompt as client with your DEMO_PASSWORD. Open the site before your meeting to allow startup. Free services sleep after 15 idle minutes. Demo edits disappear on sleep, restart or deployment.
5. Share the HTTPS link with your client privately and send the password separately. Use a separate demo per client if isolation is needed. Delete the service after the demo or rotate DEMO_PASSWORD and redeploy to revoke access.

## Test paths

- / shows the home page.
- /royal-dabba shows a single daily tiffin and a special dated for the day after startup. Sign in using the demo customer button.
- /maa-annapurna shows separate lunch and dinner.
- /royal-dabba/admin and /maa-annapurna/admin have a demo kitchen login button.
- /admin opens the platform demo. All password holders can use it.

## Troubleshooting

If the build cannot locate Dockerfile, verify the uploaded directory structure. If startup fails, check the Render logs, environment variable name and password length. A 401 response on the home page before signing in is expected. The health check must point to /healthz. If the browser remembers the wrong password, try a new private window.

References: https://render.com/docs/free and https://render.com/docs/docker
