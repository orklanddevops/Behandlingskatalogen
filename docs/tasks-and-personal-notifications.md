# Mine oppgaver og personlig e-postvarsling

## Funksjon og tilgang

«Mine oppgaver» er første fane på Min side. Listen beregnes fra eksisterende registreringer, uten egne kopier av oppgavene. Rettede forhold forsvinner fra listen. Rollefilteret gjelder alle fire faner.

Listen viser behandlinger med behov for revidering eller nært forestående frist, manglende systemeier/systemadministrator og bekreftet deaktiverte/slettede personkoblinger. En teknisk oppslagsfeil i Entra tolkes ikke som en slettet konto. Systemeier og administrator har oppfølgingsansvar; superbruker og IT-ressurs får informasjon om sine systemer. Hver behandling vises én gang selv om flere systemer/roller gir treff. Eksisterende skrivetilganger gjelder fortsatt.

Administrator finner systemer uten identifiserbar ansvarlig under Innstillinger, inkludert manglende systeminformasjon og systemer der alle eiere/administratorer er bekreftet deaktivert eller slettet. De utvidede innstillingene krever ADMIN, også i miljøer med deaktivert lokal sikkerhet. Personlige oppgaver og varslingsvalg krever innlogging og brukerens Entra-objekt-ID. Bruker-ID og mottakeradresse kan ikke velges i klienten.

Personvernombud velges i Entra. Funksjonsadressen vises som «Kontakt personvernombudet» på forsiden og under oppgavene. Personvalget tildeler ingen rettigheter. Bare funksjonsadressen er offentlig tilgjengelig; persondata og e-postoppsett ligger i et separat administrativt API.

## Revisjon

Standard er 12 måneder og påminnelse 30 dager før fristen. Administrator kan velge 1–60 måneder og 0–365 dager. Endring av intervallet flytter ikke eksisterende frister. Det nye intervallet brukes ved opprettelse og når gjennomgang bekreftes/registreringen ferdigstilles. Eksisterende nattlig revisjonsjobb setter forfalte behandlinger til «Trenger revidering».

## Klargjør Microsoft Graph

1. Behold eksisterende Entra-applikasjon og serverens app-innlogging. Ingen klienthemmeligheter skal legges inn i nettsidens skjema.
2. Gi applikasjonen Microsoft Graph **Mail.Send (Application)** med administratorgodkjenning. Brukeroppslag krever eksisterende **User.Read.All (Application)**.
3. Opprett/velg en dedikert Exchange Online-postkasse, og begrens applikasjonens postkassetilgang til denne gjennom Exchange-oppsettet. Ikke tildel bred postkassetilgang hvis den kan avgrenses.
4. Under administrasjon → Innstillinger: lagre personvernombud, funksjonsadresse, intervall og Graph-avsender/svaradresse. Denne versjonen sender bare til interne adresser på `orkland.kommune.no`.
5. Trykk **Send testmelding til meg**. Mottakeren hentes fra den innloggede administratorens aktive Entra-konto.
6. Når meldingen faktisk har kommet frem, trykk **Bekreft mottak og aktiver** med samme administrator innen 24 timer. HTTP 202 fra Graph betyr akseptert for behandling; det beviser ikke levering.
7. Brukerne må selv krysse av **Ønsker e-postvarsling** under Mine oppgaver. Standard er av. Valget lagres per Entra-objekt-ID og følger brukeren mellom nettlesere.

Endring av avsender, avsendernavn, svaradresse eller applikasjonsinnlogging krever ny test og bekreftelse. Test mot gjeldende oppsett er nødvendig etter utsendingsfeil. «Stans utsending» stopper felles utsending uten å slette personlige valg. Påmelding er sperret til oppsettet er bekreftet, mens avmelding alltid er mulig.

API-referanse: [Graph sendMail](https://learn.microsoft.com/en-us/graph/api/user-sendmail?view=graph-rest-1.0), [Graph permissions reference](https://learn.microsoft.com/en-us/graph/permissions-reference).

## Ukentlig jobb og drift

Standardtid er mandag 08.00, Europe/Oslo. VM Compose støtter:

- `NOTIFICATIONS_ENABLED=true`: gjør Graph-funksjonen tilgjengelig; aktiverer ingen utsending før test, bekreftelse og personlig påmelding.
- `NOTIFICATIONS_CRON=0 0 8 * * MON`: tidspunkt for den planlagte jobben.
- `NOTIFICATIONS_ENABLED=false`: serverstyrt stopp av både test og oppsummeringer.

Jobben kontrollerer også etter oppstart (3 minutter), og deretter hver sjuende dag, for å kunne ta igjen en manglende kjøring i inneværende uke. Derfor kan første oppsummering etter driftsstans komme en annen ukedag. Database-lås hindrer samtidige jobber på flere instanser. Det gjøres maksimalt ett utsendingsforsøk per person per kalenderuke, også etter omstart og usikre nettverksfeil.

Bare åpne oppgaver med oppfølgingsansvar tas med i e-posten, uavhengig av valgt rollefilter i nettsiden. Ingen tomme oppsummeringer sendes. Mottaker og kontoens aktive status slås opp på nytt i Entra før hver utsending. Gjester, deaktiverte, slettede og eksterne mottakere får ikke e-post. Oppgaver og samtykke kontrolleres på nytt rett før sending.

Ved Graph-/oppslagsfeil under test eller ukentlig utsending pauses utsending, og administrator må teste og bekrefte oppsettet igjen. Ved timeout kan Graph allerede ha mottatt meldingen; derfor prøves samme person/uke ikke automatisk på nytt. Administrativ logg skiller mellom akseptert, avvist, usikkert og hoppet over. Akseptert betyr ikke at leveringen er bekreftet. Den eksisterende, separate e-postflyten for manuell revisjonsvarsling er uendret og styres fortsatt av sine opprinnelige servervalg.

Migrasjon V1.56 legger til egne tabeller for innstillinger, endringslogg, personlige valg og ukentlige sendeforsøk. Eksisterende innstillinger, personer, systemdata, koblinger og revisjonsfrister overskrives ikke. Vanlig backend-oppstart kjører migrasjonen. Sikkerhetskopier databasen som ved andre produksjonsoppgraderinger.
