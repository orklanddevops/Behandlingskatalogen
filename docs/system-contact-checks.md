# Kontroll av personkoblinger på systemer

Kontrollen leser de lagrede personkoblingene for systemeiere, systemadministratorer,
superbrukere, ressurspersoner på IT (også eldre enkeltverdier) og eldre tekniske
driftere. Den endrer aldri systeminformasjon, navn, e-postadresser, roller eller ID-er.
Fritekstfeltene for brukerstøtte og nødkontakt og ansvarlige team kontrolleres ikke;
de inneholder ikke en entydig person-ID.

## Oppsett

Eksisterende Entra-integrasjon må være konfigurert med applikasjonstilgang til
Microsoft Graph. Bruk den eksisterende lesetillatelsen `User.Read.All` med
administratorsamtykke; funksjonen gjør bare GET-oppslag. Det trengs ingen nye
skrive- eller slettetillatelser.
Se [Microsofts dokumentasjon for Get user](https://learn.microsoft.com/graph/api/user-get)
og [accountEnabled-feltet](https://learn.microsoft.com/graph/api/resources/user).

I VM-oppsettet:

- `ENTRA_DIRECTORY_ENABLED=true` aktiverer eksisterende Entra-klient.
- `SYSTEM_CONTACT_CHECK_ENABLED=true` (standard) aktiverer kontrollen når Entra-klienten finnes.
- `SYSTEM_CONTACT_CHECK_CRON=0 30 3 * * *` er standard: hver natt kl. 03.30,
  Europe/Oslo.

Tilsvarende Spring-egenskaper er `client.entra-directory.contact-check.enabled`
og `client.entra-directory.contact-check.cron`. Kontrollen starter også to minutter
etter oppstart hvis det ennå ikke finnes noen fullført kontroll uten oppslagsfeil.
Andre installasjoner bruker samme standardverdier og kan overstyre dem som miljøvariabler.

Flyway V1.54 oppretter to separate tabeller for kontostatus og kontrollhistorikkens
siste kjøring. Eksisterende tabeller og registreringer omskrives ikke.

## Bruk

Under Admin → Personkoblinger på systemer får administratorer en samlet oversikt,
filtrering og knappen «Kontroller nå». Kontoer som var aktive ved siste kontroll,
vises bare dersom siste oppslag feilet. Varsler vises også for innloggede brukere i
systemets informasjonsfaner. Oversikten henter alltid gjeldende personkoblinger;
byttes eller fjernes en person, forsvinner den gamle koblingen fra varslene med en gang
siden lastes på nytt eller endringen lagres. Cacheopplysninger uten personkoblinger
ryddes ved neste kjøring.

## Tolkning og feilhåndtering

- `accountEnabled=false`: deaktivert konto, varsles etter første vellykkede oppslag.
- HTTP 404: avventer bekreftelse. Først etter et nytt 404-oppslag minst 12 timer senere
  vises «Kontoen finnes ikke lenger i Entra ID». Dette bekrefter fravær, ikke årsaken.
- HTTP 403/429, timeout, ugyldig respons og manglende accountEnabled:
  oppslagsfeil. Siste kjente status beholdes og merkes som tidligere status.
- Person-ID som ikke er en Entra UUID: kan ikke kontrolleres automatisk.
- Aktivering/gjenoppretting av en konto fjerner varselet etter neste vellykkede kontroll.
- Kontrollfeil eller mer enn 48 timer siden siste fullførte kontroll gir en
  synlig advarsel om ufullstendig/utdatert kontroll.

Bare ID-er som allerede er knyttet til systemer slås opp. Samme person slås opp én gang
per kjøring. Ingen søk på navn, automatisk erstatning eller gjennomgang av hele Entra-katalogen.
Tre oppslagsfeil på rad stopper kjøringen; tidligere resultater beholdes.
Kjøringen har en tidsgrense på to timer. En PostgreSQL advisory lock hindrer overlappende
kontroller fra flere backend-instanser.

API: `GET /admin/system-contact-checks` og `POST /admin/system-contact-checks/run`
krever ADMIN. `GET /system-information/{code}/contact-checks` krever innlogging.
Varslene er inne i applikasjonen; første versjon sender ikke e-post eller Teams-meldinger.
Ingen personopplysninger eller Graph-svar skrives i jobbens logger.

## Filtre under Systemer

Innloggede brukere får tre filtre i systemoversikten:

- «Uten systemeier»: ingen lagret systemeier med en person-ID.
- «Uten systemadministrator»: ingen administrator med person-ID i administratorlisten.
- «Systemeier må følges opp»: gjeldende systemeier har sist kjent status DISABLED
  eller bekreftet MISSING fra Entra-kontrollen.

Manglende eier/administrator omfatter også systemer uten rad i SYSTEM_INFORMATION.
Oppslaget starter med alle SYSTEM-oppføringer i CODELIST. Det gjør ingen nye Entra-oppslag
og endrer ingen registreringer. Skifte eller fjerning av systemeier slår ut i filteret
neste gang systemoversikten lastes. Andre personroller påvirker ikke eierfilteret.

PENDING_MISSING, UNVERIFIABLE, NOT_CHECKED og oppslagsfeil alene regnes ikke som
deaktiverte eller slettede kontoer. Tidligere bekreftet DISABLED/MISSING beholdes ved
senere oppslagsfeil. Ufullstendig/utdatert eller deaktivert kontroll forklares ved
oppfølgingsfilteret. Filtrene for manglende ansvar kan brukes selv om Entra-kontrollen er av.

GET /system-information/responsibility-status krever innlogging og returnerer bare
systemkoder og kontrollmetadata, uten personnavn eller e-postadresser. Den offentlige
systemlisten kan fortsatt leses uten innlogging.
