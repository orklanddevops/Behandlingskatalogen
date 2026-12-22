# Mine systemer

Menyvalget «Mine systemer» vises øverst i venstremenyen for innloggede brukere.
Siden har tre faner med antall treff: Systemer, Behandlinger og Databehandlere og leverandører.

## Utvalg

Backend henter innlogget brukers object-ID (`oid`) fra den validerte innloggingen.
Klienten sender bare rollefilter, ingen bruker-ID. Navn, e-post, NAVident, organisasjons-
eller gruppetilhørighet brukes ikke til å gjette personkoblinger.
Ugyldig/manglende Entra-ID gir en forklaring, uten å falle tilbake til alle systemer.

Personrollene er systemeier, systemadministrator, superbruker og ressursperson på IT.
Både listen itResponsibles og eldre enkeltverdi itResponsible støttes.
En eksplisitt tom liste har forrang over den eldre enkeltverdien.
Andre personroller, som eldre teknisk drifter, inngår ikke i denne første versjonen.

«Min rolle» filtrerer systemene. Behandlingene følger de valgte systemene via
affiliation.products, samme kobling som systemsidens behandlingsfane.
Behandlinger med status NEEDS_REVISION merkes «Trenger revidering».
Både gjeldende og historiske koblede behandlinger inngår; gyldighetsperioder
eller revisjonsstatus endres ikke av oversikten.

Leverandører hentes fra supplierIds på de valgte systemene. Databehandlere hentes
fra dataProcessing.processors på de koblede behandlingene, når dataProcessor=true.
Hver system-/behandlings-/leverandøroppføring vises én gang, med relevante roller
og koblinger som forklarer hvorfor den er med. Samme virksomhet kan ha begge funksjoner
og vises da én gang med begge begrunnelser.

Manglende eller gamle person-ID-er uten samsvar med Entra object-ID gir ikke treff.
Ingen registreringer endres eller nye koblinger opprettes automatisk.
Ingen nye oppslag mot Entra/Graph utføres ved åpning av siden.

## Tilgang og drift

GET /my-systems?role=ALL krever innlogging. Tillatte filterverdier er ALL,
OWNER, ADMINISTRATOR, SUPERUSER og IT_RESOURCE. Andre verdier gir 400.
Bare GET tilbys; andre operasjoner avvises. Endpointet gir alltid utvalget
til innlogget bruker, også for administratorer. Det finnes ingen parameter for
å se en annen brukers utvalg.

Eksisterende lese-/skrive- og administrasjonsrettigheter på de ordinære sidene
beholdes. Rollen «Superbruker» på et system gir ikke applikasjonsrollen SUPER.
Personlig systemeierskap gir heller ingen nye skriverettigheter.
Siden er en personlig oversikt som lenker til de eksisterende visningene.

Oppslaget er skrivebeskyttet og leser ett konsistent databasebilde per forespørsel.
Ingen databasemigrering eller nye miljøvariabler er nødvendige.
Det gjøres ingen offentlig caching av det personlige svaret.
