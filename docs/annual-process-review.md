# Årlig gjennomgang av behandlinger

Hver behandling har `lastReviewedDate` («Sist revidert») og `nextReviewDate`
(«Neste revisjonsfrist») i det eksisterende JSON-feltet i PROCESS.
Datoene vises i behandlingsoversikten og i redigeringsskjemaet.

## Bekreft en gjennomgang

Åpne «Redigér behandling», gjennomgå opplysningene og velg «Ferdig dokumentert».
Når status endres til ferdig dokumentert, registrerer serveren dagens dato
(Europe/Oslo) som sist revidert og neste frist ett kalenderår frem.

Er behandlingen allerede ferdig dokumentert, kan avkrysningsfeltet
«Jeg har gjennomgått behandlingen. Registrer en ny årlig gjennomgang ved lagring.»
brukes. En vanlig redigering uten denne bekreftelsen flytter ikke fristen.
Endringer på opplysningstyper eller andre tilknyttede registreringer er heller
ikke en bekreftet årlig gjennomgang.

Revisjonsdatoene beregnes på serveren. Klienten kan sende `markReviewed=true`
sammen med `status=COMPLETED` i det vanlige oppdateringskallet.
Bekreftelse med annen status avvises. Tidligere revisjonsbegrunnelse ryddes som
før når behandlingen ferdigstilles.

## Automatiske kontroller

Kl. 03.15 hver natt kontrolleres aktive behandlinger, også behandlinger under arbeid.
Kontrollen kjøres dessuten to minutter etter oppstart og deretter hver 24. time,
slik at frister som passerte mens serveren var stoppet blir fanget opp.

Fristen gjelder hele den oppgitte dagen. Først dagen etter fristen settes status
til «Trenger revidering». Behandlinger med fremtidig startdato eller passert
sluttdato hoppes over. Behandlinger med passert frist fanges opp når de blir aktive.

Kontrollen endrer bare status og eventuell revisjonsbegrunnelse. Den beholder
revisjonsdatoene og eksisterende begrunnelse. Behandlinger som allerede trenger
revidering endres ikke igjen. Automatisk statusendring registreres i ordinær
versjonshistorikk med aktør «Automatisk årlig gjennomgang».
Opprinnelige endringsstempler og navn på siste menneskelige redaktør beholdes.

Det sendes ikke e-post fra den automatiske kontrollen. Den eksisterende manuelle
revisjonsfunksjonen og dens separate e-postinnstillinger beholdes.

## Eksisterende behandlinger

Flyway V1.55 legger bare til neste frist der den mangler.
Hvis sist revidert er kjent, brukes denne datoen pluss ett kalenderår.
Ellers blir første frist ett år etter dagen migreringen kjøres.
«Sist revidert» forblir ukjent; endringsdato regnes ikke som dokumentert revisjon.
Eksisterende frister, statuser, beskrivelser, begrunnelser og koblinger beholdes.

Nye behandlinger under arbeid får første frist ett år etter opprettelsen.
Ferdigstilling eller en bekreftet gjennomgang starter en ny årsperiode.
Skuddår håndteres som kalenderår: 29. februar gir 28. februar året etter.

## Konfigurasjon

VM-oppsett i `compose.vm.yaml`:

- `ANNUAL_REVIEW_ENABLED=true` (standard).
- `ANNUAL_REVIEW_CRON=0 15 3 * * *` (standard), Europe/Oslo.

Andre oppsett kan bruke Spring-egenskapene `polly.annual-review.enabled`,
`polly.annual-review.cron` og `polly.annual-review.initial-delay`.
Deaktivering stopper kontrolljobben, men beholder registrerte datoer.
