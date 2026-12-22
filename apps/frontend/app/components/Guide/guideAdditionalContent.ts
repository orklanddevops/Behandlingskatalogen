import type { IGuideArticle, IGuideChapter } from './guideContent'

export const additionalProcessArticles: IGuideArticle[] = [
  {
    id: 'opplysninger-i-behandlingen',
    title: 'Legge til opplysningstyper og dokumenter i en behandling',
    access: 'write',
    introduction:
      'Koblingene beskriver hvilke personopplysninger som brukes i akkurat denne behandlingen.',
    steps: [
      'Åpne behandlingen og finn oversikten over opplysningstyper.',
      'Bruk opprettelseshandlingen for en opplysningskobling eller handlingen for å legge til et dokument.',
      'Velg opplysningstype eller dokument, og fyll ut relevante opplysninger om registrerte, formål og behandlingsgrunnlag som skjemaet ber om.',
      'Lagre delskjemaet og kontroller listen i behandlingen.',
    ],
    result: 'Behandlingen viser de registrerte opplysningstypene og deres behandlingsopplysninger.',
    notes: [
      'En kobling kan ha opplysninger som er spesifikke for behandlingen. Ikke endre den felles opplysningstypens betydning for å beskrive et lokalt unntak.',
      'Kontroller alltid hvilke opplysningstyper som ble lagt til fra et dokument.',
    ],
  },
  {
    id: 'lagring-og-sletting',
    title: 'Dokumentere lagringsbehov og sletting',
    access: 'write',
    introduction:
      'Bruk skjemaets lagringsfelt til å beskrive hvor lenge opplysningene trengs og hvordan perioden regnes.',
    steps: [
      'Åpne behandlingen for redigering og finn feltene for lagringsbehov.',
      'Fyll inn varighet og forklaring på når lagringstiden begynner å løpe der skjemaet ber om dette.',
      'Dokumenter relevante avklaringer og kontroller opplysningene med ansvarlig fagmiljø.',
      'Velg Lagre og les den lagrede beskrivelsen.',
    ],
    result: 'Lagringsbehovet er dokumentert i katalogen.',
    notes: [
      'Registrering av lagringstid setter ikke automatisk i gang sletting i fagsystemet. Selve gjennomføringen må håndteres i virksomhetens øvrige rutiner og løsninger.',
    ],
  },
  {
    id: 'pvk-og-risikovurdering',
    title: 'Finne risikovurderinger og personvernkonsekvensvurdering',
    access: 'public',
    introduction:
      'Behandlingen kan vise koblinger og status knyttet til personvernkonsekvensvurdering og annen dokumentasjon.',
    steps: [
      'Åpne behandlingen og se opplysningene om personvernkonsekvensvurdering (PVK), risiko og relevante dokumentlenker.',
      'Les eventuelle meldinger om at ekstern dokumentasjon ikke kunne hentes.',
      'Følg tilgjengelige lenker til kildesystemet når du har tilgang til det.',
    ],
    result: 'Du finner registrert vurderingsgrunnlag og kan følge det opp i riktig løsning.',
    notes: [
      'En feil ved henting er ikke det samme som at vurderingen mangler. En eldre, manuell PVK-registrering kan vises uten at den lenger kan redigeres i katalogen.',
    ],
  },
  {
    id: 'avslutte-eller-slette-behandling',
    title: 'Vurdere avslutning eller sletting av en behandling',
    access: 'write',
    introduction: 'Å avslutte en aktivitet og å slette dokumentasjonen er forskjellige handlinger.',
    steps: [
      'Avklar om aktiviteten er avsluttet eller om registreringen faktisk er feilopprettet.',
      'Ved avsluttet aktivitet, kontroller gyldighetsperiode og relevante opplysninger i behandlingsskjemaet.',
      'Ved behov for sletting, kontroller koblinger og les slettebekreftelsen før du gjennomfører.',
      'Hvis sletting avvises på grunn av registrert bruk, undersøk avhengighetene før du forsøker igjen.',
    ],
    result: 'Du behandler dokumentasjonen i tråd med det som faktisk har skjedd med aktiviteten.',
    notes: [
      'Sletting i katalogen sletter ikke personopplysninger i systemene som behandlingen viser til.',
    ],
  },
]

export function createAdditionalGuideChapters(updated: string): IGuideChapter[] {
  return [
    {
      updated: updated,
      slug: 'opplysninger-og-dokumenter',
      title: 'Opplysningstyper og dokumenter',
      access: 'public',
      summary: 'Beskriv hvilke opplysninger og dokumenter som inngår i behandlingene.',
      articles: [
        {
          id: 'finne-opplysningstype',
          title: 'Finne og forstå en opplysningstype',
          access: 'public',
          introduction:
            'Opplysningstyper beskriver typer informasjon, for eksempel navn eller kontaktinformasjon, uten å registrere opplysningene om bestemte personer.',
          steps: [
            'Velg Opplysningstyper i venstremenyen eller bruk det globale søket.',
            'Åpne opplysningstypen og les beskrivelse, kategorisering og eventuell begrepsdefinisjon.',
            'Følg koblingene til behandlinger og dokumenter for å se hvor opplysningstypen brukes.',
          ],
          result:
            'Du får oversikt over hva opplysningstypen betyr og hvilke registreringer den inngår i.',
          notes: [
            'Begrepsdefinisjonen kan lenke til begrepskatalogen. Den krever innlogging for å åpnes.',
          ],
        },
        {
          id: 'registrere-opplysningstype',
          title: 'Opprette eller redigere en opplysningstype',
          access: 'write',
          introduction:
            'Gjenbruk eksisterende opplysningstyper der de beskriver det samme informasjonsbehovet.',
          steps: [
            'Søk etter opplysningstypen før du oppretter en ny.',
            'Velg Opprett ny opplysningstype i oversikten, eller åpne en eksisterende oppføring og velg redigeringshandlingen.',
            'Fyll ut navn, beskrivelse og aktuelle kategorier. Velg eventuell begrepsdefinisjon fra søkeresultatene.',
            'Kontroller relevante søkeord og øvrige felt i skjemaet, og velg Lagre.',
          ],
          result: 'Opplysningstypen kan knyttes til dokumenter og behandlinger.',
          notes: [
            'Bare godkjente begreper kan velges på nye opplysningstyper. Hvis riktig begrep mangler, må det opprettes eller godkjennes i begrepskatalogen.',
            'Endring av en delt opplysningstype kan påvirke hvordan den forstås i flere registreringer. Kontroller bruken før du endrer betydningen.',
          ],
        },
        {
          id: 'finne-dokument',
          title: 'Finne og forstå et dokument',
          access: 'public',
          introduction:
            'Et dokument i katalogen beskriver en dokumenttype og opplysningstypene den inneholder.',
          steps: [
            'Velg Dokumenter i venstremenyen og åpne ønsket oppføring.',
            'Les navn, beskrivelse, datatilgangsklasse og listen over opplysningstyper.',
            'Se koblinger til behandlinger der dokumentet er brukt.',
          ],
          result: 'Du ser hvilke opplysningstyper som er dokumentert som del av dokumenttypen.',
          notes: [
            'Et dokument her er ikke nødvendigvis en opplastet fil. Registreringen kan for eksempel beskrive en søknad eller et vedtak.',
          ],
        },
        {
          id: 'registrere-dokument',
          title: 'Opprette eller redigere et dokument',
          access: 'write',
          introduction:
            'Bruk dokumentregistreringer når flere behandlinger skal kunne gjenbruke samme samling av opplysningstyper.',
          steps: [
            'Åpne Dokumenter og velg opprettelseshandlingen, eller åpne dokumentet og velg redigering.',
            'Fyll ut Navn og Beskrivelse, og velg Datatilgangsklasse etter kommunens retningslinjer.',
            'Legg til relevante opplysningstyper og kontroller eventuelle kategorier av registrerte.',
            'Velg Lagre og kontroller opplysningstypene i den lagrede dokumentregistreringen.',
          ],
          result: 'Dokumentet er tilgjengelig for kobling til behandlinger.',
          notes: [
            'Endring av dokumentets innhold og kobling av et dokument til en behandling er forskjellige handlinger. Kontroller også behandlingen når dokumentasjonen endres.',
          ],
        },
        {
          id: 'slette-felles-oppforing',
          title: 'Kontrollere bruken før du sletter',
          access: 'write',
          introduction: 'Opplysningstyper og dokumenter kan være brukt flere steder.',
          steps: [
            'Åpne oppføringen og kontroller de tilknyttede behandlingene og øvrige koblinger.',
            'Avklar om det er selve oppføringen eller bare en kobling i en behandling som skal fjernes.',
            'Bruk slettehandlingen bare når oppføringen skal bort, og les bekreftelsen før du gjennomfører.',
            'Hvis sletting avvises fordi oppføringen er i bruk, følg opp koblingene før du prøver igjen.',
          ],
          result:
            'Du unngår å forveksle fjerning fra én behandling med sletting av en felles registrering.',
          notes: [
            'Avbryt slettehandlingen hvis du er usikker på hvilke registreringer som blir berørt.',
          ],
        },
      ],
    },
    {
      updated: updated,
      slug: 'eksterne-virksomheter',
      title: 'Eksterne virksomheter og utleveringer',
      access: 'public',
      summary:
        'Forstå eksterne parter, databehandlere, leverandører og utlevering av opplysninger.',
      articles: [
        {
          id: 'skille-virksomhetsroller',
          title: 'Skille mellom ekstern part, leverandør og databehandler',
          access: 'public',
          introduction:
            'Den samme virksomheten kan ha flere roller i katalogen, og koblingene beskriver hva den brukes til.',
          steps: [
            'Bruk Eksterne parter når du skal se parter kommunen samhandler med, blant annet mottakere av utleveringer.',
            'Bruk Databehandlere og leverandører for registrerte virksomheter med avtale- og behandlingsopplysninger.',
            'Kontroller koblingene fra systemet eller behandlingen for å se hvilken rolle virksomheten har i den aktuelle sammenhengen.',
          ],
          result: 'Du finner riktig registrering og sammenheng før du endrer opplysninger.',
          notes: [
            'At en virksomhet er valgt som leverandør på et system, dokumenterer ikke automatisk at den er databehandler i alle behandlinger.',
          ],
        },
        {
          id: 'lese-databehandler',
          title: 'Finne databehandlere og leverandører',
          access: 'public',
          introduction:
            'Registreringen samler navn, avtaleopplysninger og koblinger til behandlinger.',
          steps: [
            'Velg Databehandlere og leverandører eller søk etter navnet i det globale søket.',
            'Åpne virksomheten og kontroller referanse til avtale, avtaleeier, fagansvarlig, land og øvrige registrerte opplysninger.',
            'Følg listen over relaterte behandlinger. Bruk systemets Systeminformasjon for å se leverandørkoblinger.',
          ],
          result: 'Du får oversikt over hvor virksomheten er registrert brukt.',
        },
        {
          id: 'registrere-databehandler',
          title: 'Opprette og vedlikeholde en databehandler eller leverandør',
          access: 'write',
          introduction: 'Undersøk om virksomheten allerede er registrert før du legger den til.',
          steps: [
            'Velg Databehandlere og leverandører og Opprett ny databehandler, eller åpne en eksisterende oppføring og velg Redigér.',
            'Fyll ut navn og referanse til overordnet databehandleravtale der det er relevant.',
            'Registrer avtaleeier, fagansvarlig, merknader og opplysningene om land og eventuell overføring til utlandet som skjemaet ber om.',
            'Velg Lagre. Knytt virksomheten til riktig behandling eller velg den som leverandør under systemets Systeminformasjon.',
          ],
          result: 'Virksomheten kan gjenbrukes i relevante registreringer.',
          notes: [
            'Oppføringens navn på knappen er fortsatt Opprett ny databehandler, selv om siden heter Databehandlere og leverandører.',
            'Avklar avtale- og overføringsopplysninger med ansvarlig fagmiljø når du er usikker.',
          ],
        },
        {
          id: 'lese-utlevering',
          title: 'Finne en utlevering',
          access: 'public',
          introduction:
            'En utlevering dokumenterer overføring av opplysninger til en ekstern part.',
          steps: [
            'Velg Utleveringer i venstremenyen.',
            'Søk på navn eller mottaker og åpne ønsket utlevering.',
            'Les mottaker, behandlingsgrunnlag og opplysningene som er registrert. Følg koblingene til relaterte behandlinger.',
          ],
          result: 'Du ser hva som er dokumentert om utleveringen og hvor den brukes.',
        },
        {
          id: 'registrere-utlevering',
          title: 'Opprette eller redigere en utlevering',
          access: 'write',
          introduction:
            'Mottakeren må være tilgjengelig som ekstern part for å kunne velges i registreringen.',
          steps: [
            'Velg Utleveringer og Opprett ny utlevering, eller åpne en eksisterende utlevering for redigering.',
            'Velg mottaker og fyll ut navn og de øvrige opplysningene i skjemaet.',
            'Registrer behandlingsgrunnlag og relevante opplysningstyper. Kontroller beskrivelsen av hva som utleveres.',
            'Lagre utleveringen og kontroller at den er knyttet til de aktuelle behandlingene.',
          ],
          result:
            'Utleveringen inngår i katalogens oversikt med koblinger til mottaker og behandlinger.',
          notes: [
            'Hvis mottakeren mangler i valgene, må administrator opprette eller korrigere den eksterne parten i kodeverket.',
          ],
        },
        {
          id: 'administrere-ekstern-part',
          title: 'Legge til ekstern part og organisasjonsnummer',
          access: 'admin',
          introduction:
            'Eksterne parter administreres i kodeverket og kan brukes som mottakere og andre parter i registreringene.',
          steps: [
            'Åpne Admin og Administrering av kodeverk, og velg kodeverket for eksterne parter.',
            'Søk etter virksomheten for å unngå duplikater, og velg Legg til ny eller rediger eksisterende oppføring.',
            'Fyll ut navn, beskrivelse og organisasjonsnummer når det er relevant. Nye oppføringer får automatisk ID der kodeverket bruker dette.',
            'Lagre og kontroller at parten kan velges i den aktuelle registreringen.',
          ],
          result: 'Virksomheten kan velges som ekstern part med tilhørende organisasjonsnummer.',
          notes: [
            'Faste og eksternt forvaltede koder skal beholdes. Ikke opprett en alternativ kode for å omgå en eksisterende oppføring.',
          ],
        },
      ],
    },
    {
      updated: updated,
      slug: 'kommunen-som-databehandler',
      title: 'Orkland kommune som databehandler',
      access: 'public',
      summary: 'Dokumenter oppdrag der kommunen behandler opplysninger på vegne av andre.',
      articles: [
        {
          id: 'finne-oppdrag',
          title: 'Finne registreringer der kommunen er databehandler',
          access: 'public',
          introduction:
            'Disse registreringene har en egen oversikt, adskilt fra kommunens øvrige behandlinger.',
          steps: [
            'Velg Orkland kommune som databehandler i venstremenyen.',
            'Åpne oppdraget eller registreringen du skal lese.',
            'Kontroller hvem som er behandlingsansvarlig, formål, systemer, gyldighetsperiode og referanse til databehandleravtale.',
          ],
          result:
            'Du ser hvordan oppdraget er dokumentert og hvilken ekstern part kommunen utfører det for.',
          notes: [
            'Denne oversikten er ikke det samme som Databehandlere og leverandører, der kommunen registrerer andre virksomheter.',
          ],
        },
        {
          id: 'vedlikeholde-oppdrag',
          title: 'Opprette eller oppdatere et databehandleroppdrag',
          access: 'write',
          introduction:
            'Bruk denne oversikten når kommunen selv har rollen som databehandler i den aktuelle registreringen.',
          steps: [
            'Åpne Orkland kommune som databehandler og velg Opprett ny behandling, eller rediger en eksisterende registrering.',
            'Fyll ut Navn, velg Behandlingsansvarlig, og beskriv oppdraget og formålet.',
            'Kontroller gyldighetsperiode, systemer, opplysninger om særlige kategorier og referanse til databehandleravtale.',
            'Velg Lagre og les gjennom registreringen.',
          ],
          result: 'Oppdraget er dokumentert i oversikten for kommunen som databehandler.',
          notes: [
            'Kontroller at du bruker riktig oversikt før du registrerer, slik at samme oppdrag ikke dokumenteres dobbelt.',
          ],
        },
      ],
    },
    {
      updated: updated,
      slug: 'begrepskatalogen',
      title: 'Begrepskatalogen',
      access: 'signedIn',
      summary: 'Finn, forklar, godkjenn og koble begreper som brukes i dokumentasjonen.',
      articles: [
        {
          id: 'soke-begrep',
          title: 'Søke og filtrere i begrepskatalogen',
          access: 'signedIn',
          introduction: 'Begrepskatalogen samler felles definisjoner og forklaringer.',
          steps: [
            'Velg Begrepskatalog i venstremenyen.',
            'Skriv i Søk etter begrep. Etter tre tegn kan du velge et forslag. Du kan også søke i definisjon og øvrig tekst.',
            'Avgrens med Fagområde og Begrepsstatus ved behov, og velg Søk.',
            'Åpne begrepet fra trefflisten. Bruk Nullstill for å tømme søket og filtrene.',
          ],
          result: 'Du finner begreper med definisjon, forklaring, eksempler, kilder og relasjoner.',
          notes: ['Fagområde kan velges fra forslag etter tre tegn eller angis med hele navnet.'],
        },
        {
          id: 'registrere-begrep',
          title: 'Opprette eller redigere et begrep',
          access: 'write',
          introduction:
            'En tydelig definisjon gjør at begrepet kan forstås og brukes likt på tvers av fagområder.',
          steps: [
            'Velg Opprett begrep, eller åpne et eksisterende begrep og velg Rediger begrep.',
            'Fyll ut Navn på begrepet, Definisjon på begrepet, Begrepsforklaring, Eksempler og Kilder.',
            'Registrer Fagområde, Begrepseier, Dato sist revidert og Begrepsstatus.',
            'Velg Lagre begrep og kontroller den lagrede oppføringen.',
          ],
          result:
            'Begrepet kan videreutvikles, kobles til andre begreper og brukes i dokumentasjonen etter gjeldende status.',
          notes: [
            'Begrepseier kan være ansvarlig person eller enhet. Importerte begreper bør kontrolleres og tilpasses før de godkjennes.',
          ],
        },
        {
          id: 'begrepsstatus',
          title: 'Bruke statusene Utkast, Til godkjenning, Godkjent og Utgått',
          access: 'write',
          introduction: 'Status viser hvor begrepet er i den faglige gjennomgangen.',
          steps: [
            'Bruk Utkast mens oppføringen utarbeides, og Til godkjenning når den er klar til vurdering.',
            'Kontroller definisjon, fagområde, begrepseier, revisjonsdato og kilder før du velger Godkjent.',
            'Bruk Utgått når begrepet ikke lenger skal velges på nye opplysningstyper.',
            'Lagre og kontroller statusen i visningen.',
          ],
          result: 'Godkjente begreper kan velges på nye opplysningstyper.',
          notes: [
            'Statusvalget sender ikke i seg selv en godkjenningsforespørsel eller e-post. Følg kommunens avtalte rutine for faglig godkjenning.',
            'Tidligere registrerte koblinger beholdes selv om et begrep går ut av bruk.',
          ],
        },
        {
          id: 'relatere-begreper',
          title: 'Opprette og fjerne relasjoner mellom begreper',
          access: 'write',
          introduction: 'Relasjoner beskriver hvordan begrepene henger sammen.',
          steps: [
            'Åpne begrepet for redigering og finn Relasjoner til andre begreper.',
            'Velg Relasjonstype. Les forklaringen på retningen: valget beskriver det andre begrepet i forhold til dette begrepet.',
            'Søk etter begrepet, velg Finn begrep og deretter Legg til ved riktig treff.',
            'Velg Lagre begrep. For å fjerne en relasjon velger du Fjern og lagrer på nytt.',
          ],
          result: 'Ved lagring opprettes eller fjernes også motrelasjonen automatisk.',
          notes: ['Du trenger ikke registrere samme relasjon manuelt på begge begrepene.'],
        },
      ],
    },
    {
      updated: updated,
      slug: 'oversikt-og-kvalitet',
      title: 'Oversikter, eksport og kvalitet',
      access: 'public',
      summary: 'Bruk dashboard, organisasjonsstruktur og eksport til oversikt og oppfølging.',
      articles: [
        {
          id: 'dashboard',
          title: 'Bruke dashboardet',
          access: 'public',
          introduction:
            'Dashboardet viser oppsummeringer av registrerte behandlinger og organisering.',
          steps: [
            'Velg Dashboard i venstremenyen.',
            'Velg statusutvalget du vil undersøke, for eksempel alle eller ferdig dokumenterte behandlinger.',
            'Les oversikten over enheter og diagrammene. Følg tilgjengelige lenker for å undersøke registreringene bak tallene.',
            'Bruk Prøv igjen hvis data ikke kan hentes.',
          ],
          result:
            'Du kan bruke registrerte data til å finne områder som trenger nærmere oppfølging.',
          notes: [
            'Tallene avhenger av hva som er registrert og valgt statusfilter. Dashboardets behandlingsstatistikk omfatter ikke oversikten Orkland kommune som databehandler.',
          ],
        },
        {
          id: 'eksportere-behandlinger',
          title: 'Eksportere behandlinger til Word',
          access: 'public',
          introduction:
            'Der en behandlingsoversikt har Eksportér, kan du laste ned dokumentasjon for oversiktens utvalg.',
          steps: [
            'Åpne den relevante behandlingsoversikten, for eksempel fra et system, en enhet eller en overordnet behandlingsaktivitet.',
            'Velg Eksportér og les valgene i Velg eksportmetode.',
            'Velg Eksport for intern bruk eller Eksport for ekstern bruk.',
            'Åpne Word-filen og kontroller at utvalg og innhold er riktig før den brukes eller deles.',
          ],
          result: 'Du har en nedlastet kopi av den eksporterte dokumentasjonen.',
          notes: [
            'Eksporten er et øyeblikksbilde og oppdateres ikke når katalogen endres. Ikke anta at all tekst du har skrevet i et søkefelt automatisk avgrenser en eksport; kontroller filen.',
          ],
        },
        {
          id: 'organisasjonsstruktur',
          title: 'Finne enhet og leder i organisasjonsstrukturen',
          access: 'signedIn',
          introduction:
            'Organisasjonskartet viser katalogens lagrede kopi av opplysninger fra eADM.',
          steps: [
            'Velg Organisasjonsstruktur i venstremenyen.',
            'Søk etter avdeling, avdelingsnummer eller leder, eller utvid grenene i kartet.',
            'Les tidspunktet for siste oppdatering og eventuelle meldinger om manglende eller utdatert datagrunnlag.',
            'Velg Last inn oversikten for å hente den lagrede oversikten på nytt.',
          ],
          result: 'Du finner enheter og tilhørighet ut fra sist hentede organisasjonsdata.',
          notes: [
            'Endringer i den eksternt forvaltede organisasjonen gjøres i eADM. Last inn oversikten er ikke det samme som å hente nye data fra eADM.',
          ],
        },
        {
          id: 'oppdatere-organisasjon',
          title: 'Hente organisasjonskartet på nytt fra eADM',
          access: 'admin',
          introduction: 'Administrator kan starte ny henting når integrasjonen er aktivert.',
          steps: [
            'Åpne Organisasjonsstruktur og kontroller status og siste oppdatering.',
            'Velg Hent på nytt fra eADM hvis knappen er tilgjengelig.',
            'Vent på resultatet og kontroller eventuelle feilmeldinger før du bruker oversikten.',
          ],
          result: 'Den lagrede organisasjonsoversikten oppdateres når hentingen lykkes.',
          notes: [
            'Automatisk daglig oppdatering krever at integrasjonen er aktivert. Ved feil kan tidligere hentede opplysninger fortsatt vises.',
          ],
        },
        {
          id: 'varsler-og-datakvalitet',
          title: 'Bruke varsler til å undersøke datakvalitet',
          access: 'admin',
          introduction:
            'Varsler er en egen hendelsesoversikt og er forskjellig fra Mine oppgaver og e-postvarsling.',
          steps: [
            'Åpne Admin og Varsler.',
            'Avgrens med Type varsel og nivået Info, Advarsel eller Feil.',
            'Åpne lenkene til berørt behandling, opplysningstype eller utlevering.',
            'Undersøk registreringen og rett eventuelle feil. Bruk Alle for å vise alle nivåer igjen.',
          ],
          result: 'Du finner registreringer som bør kontrolleres nærmere.',
          notes: [
            'En hendelse beskriver et registrert forhold på et tidspunkt. Den er ikke nødvendigvis en åpen personlig oppgave, og den sendes ikke automatisk som e-post.',
          ],
        },
      ],
    },
    {
      updated: updated,
      slug: 'administrasjon',
      title: 'Administrasjon',
      access: 'admin',
      summary:
        'Vedlikehold kodeverk, importer kilder, følg opp personkoblinger og administrer felles innstillinger.',
      articles: [
        {
          id: 'vedlikeholde-kodeverk',
          title: 'Opprette, redigere og kontrollere bruk av kodeverk',
          access: 'admin',
          introduction:
            'Kodeverk inneholder valgene som brukes i skjemaene, blant annet systemer, overordnede behandlingsaktiviteter og eksterne parter.',
          steps: [
            'Åpne Admin og Administrering av kodeverk, og velg riktig kodeverk.',
            'Søk eller finn oppføringen før du eventuelt velger Legg til ny.',
            'Fyll ut navn, beskrivelse og eventuelle tilleggsfelt. Automatisk ID tildeles for nye oppføringer i kodeverk som bruker dette.',
            'Bruk Vis bruk for å undersøke koblinger, og Redigér for å endre en eksisterende oppføring.',
            'Kontroller bruken før du velger Slett og leser bekreftelsen.',
          ],
          result: 'Felles valg holdes oppdatert uten å opprette unødvendige duplikater.',
          notes: [
            'Overordnede behandlingsaktiviteter bruker prefikset OBA. Eksisterende ID-er og faste eller eksterne koder beholdes.',
            'Organisasjonskodeverk som forvaltes i eADM skal endres der. Team administreres separat.',
          ],
        },
        {
          id: 'importere-lover',
          title: 'Søke, forhåndsvise og importere lover og forskrifter',
          access: 'admin',
          introduction:
            'Lovdata-søket gjør et større søkegrunnlag tilgjengelig uten at alt legges inn som valg i behandlingsskjemaene.',
          steps: [
            'Åpne Administrering av kodeverk og velg Importer lover og forskrifter fra Lovdata.',
            'Kontroller status for oppdateringen. Søk med Søkeord og avgrens med Dokumenttype.',
            'Velg Forhåndsvis ved riktig treff, og kontroller tittel, kilde og øvrige opplysninger.',
            'Velg Legg til i kommunens lovregister for regelverket som skal være tilgjengelig i katalogen.',
          ],
          result: 'Utvalgt regelverk kan velges som supplerende hjemmel i behandlingsgrunnlag.',
          notes: [
            'Søkegrunnlaget omfatter gjeldende lover og sentrale forskrifter, ikke lokale forskrifter.',
            'Eksisterende oppføringer, beskrivelser og koblinger beholdes ved treff på allerede registrert regelverk. Nattlig oppdatering av søkegrunnlaget importerer ikke automatisk alle lover til kodeverket.',
            'Hvis oppdateringen feiler, les statusmeldingen og kontroller når datagrunnlaget sist ble oppdatert.',
          ],
        },
        {
          id: 'fjerne-ubrukte-lover',
          title: 'Fjerne lover som ikke er i bruk',
          access: 'admin',
          introduction:
            'Oppryddingen gjelder lovoppføringer i kommunens kodeverk og starter med en forhåndskontroll.',
          steps: [
            'Velg nasjonalt lovverk i Administrering av kodeverk.',
            'Velg Fjern ubrukte lover ved siden av Legg til ny.',
            'Les antall og listen over lovoppføringer som kan fjernes.',
            'Velg Bekreft sletting hvis listen er riktig, eller Avbryt. Ved melding om at bruken er endret må du kontrollere på nytt.',
          ],
          result: 'Oppføringene som fortsatt er ubrukte ved sletting fjernes fra kodeverket.',
          notes: [
            'Bruk i behandlinger, opplysningskoblinger og utleveringer kontrolleres, også for avsluttede registreringer. Oppføringer som er i bruk beholdes.',
            'Lovdatas søkeregister beholdes, slik at regelverk kan importeres igjen senere.',
          ],
        },
        {
          id: 'importere-begreper',
          title: 'Importere begreper fra data.norge.no',
          access: 'admin',
          introduction:
            'Importer relevante kildebegreper som utgangspunkt for kommunens egne definisjoner.',
          steps: [
            'Åpne Administrering av kodeverk og velg Importer begreper fra data.norge.no.',
            'Søk etter begrepet og velg Forhåndsvis ved et relevant treff.',
            'Kontroller definisjon, utgiver, kilde og opplysninger om eventuell eksisterende import.',
            'Velg Importer som utkast, og åpne deretter begrepet i begrepskatalogen for faglig gjennomgang.',
          ],
          result:
            'Begrepet er tilgjengelig som utkast og er ikke automatisk godkjent for nye opplysningstyper.',
          notes: [
            'Behold kildehenvisningen og kontroller at definisjonen passer til kommunens bruk av begrepet.',
          ],
        },
        {
          id: 'kontrollere-personkoblinger',
          title: 'Kontrollere deaktiverte og slettede personkoblinger',
          access: 'admin',
          introduction:
            'Nattlig kontroll sammenholder personkoblinger på systemer med kontostatus i Entra ID.',
          steps: [
            'Åpne Admin og Personkoblinger på systemer.',
            'Kontroller siste forsøk og siste fullførte kontroll uten oppslagsfeil.',
            'Bruk Søk i personkoblinger og Kontostatus til å finne aktuelle registreringer.',
            'Velg Kontroller nå for en ny kontroll når funksjonen er aktivert. Åpne deretter berørte systemer og korriger Systemansvar.',
          ],
          result:
            'Du kan følge opp ansvar som er knyttet til deaktiverte eller bekreftet slettede kontoer.',
          notes: [
            'En konto som ikke finnes bekreftes med to oppslag med minst 12 timers mellomrom. En teknisk oppslagsfeil gir ikke slik bekreftelse.',
            'Kontrollen endrer ikke automatisk registrerte navn, kontaktopplysninger eller ansvar.',
          ],
        },
        {
          id: 'innstillinger-personvern-revisjon',
          title: 'Endre personvernkontakt og revisjonsintervall',
          access: 'admin',
          introduction:
            'Innstillinger inneholder både eldre fellesinnstillinger og oppsettet for personvern, revisjon og e-post.',
          steps: [
            'Åpne Admin og Innstillinger.',
            'Velg personvernombud fra Entra ID og angi Funksjonsadresse til personvernombudet der det skal brukes en felles postboks.',
            'Velg Revisjonsintervall i måneder og Påminnelse før revisjonsfrist, i dager.',
            'Velg Lagre felles oppsett. Hvis du endrer Forsidemelding eller standarddokumentet i øverste del av siden, brukes den delens egen Lagre-knapp.',
          ],
          result: 'Kontaktadressen og felles valg er oppdatert.',
          notes: [
            'Personvalget tildeler ingen nye tilganger. Funksjonsadressen brukes i Kontakt personvernombudet.',
            'Nytt revisjonsintervall brukes ved nye behandlinger og bekreftet gjennomgang. Eksisterende revisjonsfrister flyttes ikke.',
          ],
        },
        {
          id: 'drifte-epostvarsling',
          title: 'Teste, aktivere og stanse Microsoft Graph-varsling',
          access: 'admin',
          introduction:
            'Felles utsending krever et fungerende oppsett og bekreftelse fra en administrator før brukerne kan melde seg på.',
          steps: [
            'Få serveransvarlig til å konfigurere applikasjonstilgang og nødvendig Graph-tilgang for avsenderpostkassen.',
            'Under Innstillinger fyller du ut Avsenderadresse, Avsendernavn og eventuell Svaradresse, og velger Lagre felles oppsett.',
            'Velg Send testmelding til meg. Kontroller at meldingen faktisk er mottatt, og velg Bekreft mottak og aktiver med samme administratorkonto innen 24 timer.',
            'Bruk Stans utsending for å pause felles utsending. Etter feil eller endring av avsender eller autentisering må oppsettet testes og bekreftes igjen.',
          ],
          result:
            'Personlig ukesoppsummering er tilgjengelig når oppsettet er aktivt og bekreftet.',
          notes: [
            'Hemmeligheter legges inn på serveren, ikke i brukergrensesnittet. Denne versjonen sender oppsummeringer til interne kommuneadresser.',
            'Brukerne må selv velge Ønsker e-postvarsling. Ingen tomme oppsummeringer sendes, og utsendingsforsøk gjentas ikke automatisk for samme person i samme kalenderuke.',
            'Mail log er den eldre e-postflytens logg og er ikke en fullstendig leveringslogg for de nye ukesoppsummeringene. Ved leveringsproblemer må serveransvarlig undersøke Graph og utsendingsloggen.',
          ],
        },
        {
          id: 'historikk-og-endringer',
          title: 'Undersøke endringer og versjonshistorikk',
          access: 'admin',
          introduction: 'Historikk hjelper deg å undersøke når opplysninger ble endret.',
          steps: [
            'Åpne Admin og Endringer i behandlinger for å undersøke feltendringer i et tidsrom.',
            'Velg Felt, Fra dato og Til dato og hent resultatet.',
            'Åpne Versjonering for historikk for en bestemt oppføring. Bruk Søk etter ID eller velg en registrering i oversikten over siste endringer.',
            'Sammenlign relevante versjoner og følg lenkene til registreringene.',
          ],
          result: 'Du kan undersøke historikken før du følger opp en endring.',
          notes: [
            'Historikkvisningen er ikke en automatisk angrefunksjon. Korrigeringer gjøres i den aktuelle registreringen.',
          ],
        },
        {
          id: 'eldre-epostlogg',
          title: 'Undersøke den eldre e-postloggen',
          access: 'admin',
          introduction: 'Mail log viser oppføringer fra den eldre e-postfunksjonen.',
          steps: [
            'Åpne Admin og Mail log.',
            'Velg antall rader og undersøk aktuelle oppføringer og status.',
            'Oppgi tidspunkt og relevant registrering til serveransvarlig ved feil, uten å sende passord, tokens eller andre innloggingsopplysninger.',
          ],
          result: 'Du har et grunnlag for feilsøking av den eldre e-postflyten.',
          notes: [
            'Ikke bruk denne oversikten som bekreftelse på levering av den nye personlige ukesoppsummeringen.',
          ],
        },
      ],
    },
    {
      updated: updated,
      slug: 'begreper-og-sporsmal',
      title: 'Begreper og vanlige spørsmål',
      access: 'public',
      summary: 'Få hjelp med vanlige uttrykk, manglende valg, lagringsfeil og nedlasting.',
      articles: [
        {
          id: 'ord-og-sammenhenger',
          title: 'Hva betyr de vanligste ordene i katalogen?',
          access: 'public',
          introduction: 'Registreringene beskriver forskjellige deler av samme dokumentasjon.',
          steps: [
            'Behandling: en aktivitet der personopplysninger brukes til et formål. System: en app, et system eller en tjeneste som kan brukes i flere behandlinger.',
            'Opplysningstype: en type informasjon. Dokument: en beskrevet samling av opplysningstyper.',
            'Ekstern part: en part utenfor kommunen. Utlevering: dokumentert overføring av opplysninger til en ekstern mottaker.',
            'Overordnet behandlingsaktivitet: en aktivitet eller et formål som velges fra kodeverket. Det er ikke i seg selv en annen behandlingsregistrering som opplysninger arves fra.',
          ],
          result: 'Du kan bruke koblingene mellom registreringene til å forstå helheten.',
          notes: ['For faglige definisjoner, bruk Begrepskatalogen etter innlogging.'],
        },
        {
          id: 'mangler-knapp',
          title: 'Hvorfor mangler en knapp eller et kapittel?',
          access: 'public',
          introduction:
            'Handlinger og veiledning avhenger av innlogging, tilgang og valgt arbeidsmodus.',
          steps: [
            'Kontroller om du er innlogget.',
            'Hvis du har tilgang til flere arbeidsmoduser, kontroller at riktig modus er valgt i toppfeltet.',
            'Kontakt administrator hvis en nødvendig handling fortsatt mangler. Oppgi hvilken side og handling det gjelder.',
          ],
          result: 'Du kan avklare om problemet gjelder innlogging, modus eller tildelt tilgang.',
          notes: [
            'Å være registrert som systemeier eller superbruker på et system gir ikke automatisk rett til å endre opplysninger.',
          ],
        },
        {
          id: 'lagring-feiler',
          title: 'Hva gjør jeg når lagringen feiler?',
          access: 'write',
          introduction: 'Les feilmeldingen før du forsøker å lagre på nytt.',
          steps: [
            'Bruk feiloversikten til å gå til felt som må rettes.',
            'Hvis oppføringen er endret av en annen bruker, ta vare på teksten du har skrevet og hent siste versjon før du fortsetter.',
            'Ved utløpt innlogging, ta vare på endringene dine før du logger inn på nytt.',
            'Kontakt systemansvarlig med tidspunkt, side og feilmelding hvis feilen fortsetter.',
          ],
          result: 'Du unngår å gjenta samme feil og gir et bedre grunnlag for hjelp.',
          notes: [
            'Ikke del skjermbilder eller logger med personopplysninger eller innloggingsverdier uten å kontrollere innholdet.',
          ],
        },
        {
          id: 'mangler-valg',
          title: 'Hva gjør jeg når en lov, et system eller et begrep mangler?',
          access: 'signedIn',
          introduction: 'Søk først etter eksisterende oppføringer og eventuelle alternative navn.',
          steps: [
            'Kontroller stavemåte og aktive søkefiltre.',
            'For begreper: undersøk om oppføringen finnes med en annen status. Bare godkjente begreper kan velges på nye opplysningstyper.',
            'Kontakt administrator når et system, et kodeverksvalg eller en lov må legges til. Lover og begreper kan importeres selektivt fra sine kilder.',
          ],
          result: 'Du får riktig felles oppføring tilgjengelig uten unødvendige duplikater.',
        },
        {
          id: 'tom-min-side',
          title: 'Hvorfor er Min side tom eller mangler et system?',
          access: 'signedIn',
          introduction: 'Min side bygger på personkoblinger i Systemansvar og valgt rollefilter.',
          steps: [
            'Velg Alle mine roller i Min rolle.',
            'Kontroller at riktig ansattkonto er valgt på det aktuelle systemet under Systemansvar.',
            'Be en bruker med skrivetilgang korrigere koblingen ved behov, og hent oversikten på nytt.',
          ],
          result:
            'Riktige personkoblinger gjør systemet og relevante tilknytninger synlige på Min side.',
          notes: [
            'Navnelikhet er ikke nok; koblingen må peke til riktig person fra ansattoppslaget.',
          ],
        },
        {
          id: 'epost-kommer-ikke',
          title: 'Hvorfor får jeg ingen ukentlig e-post?',
          access: 'signedIn',
          introduction:
            'E-post krever både aktivt felles oppsett, personlig påmelding og åpne oppgaver du har oppfølgingsansvar for.',
          steps: [
            'Åpne Mine oppgaver og kontroller avkrysningen og informasjonen bak i-ikonet.',
            'Se om du har åpne oppgaver med oppfølgingsansvar, ikke bare oppgaver til informasjon.',
            'Kontroller innboks og uønsket e-post. Oppsummeringen sendes normalt ukentlig, ikke umiddelbart ved påmelding.',
            'Kontakt administrator hvis status viser pause eller feil, eller hvis forventet oppsummering fortsatt mangler.',
          ],
          result: 'Du kan avklare de vanligste årsakene før saken sendes videre.',
          notes: [
            'En tom oppgaveliste gir ingen e-post. Utsendingsforsøk for samme person og uke gjentas ikke automatisk etter en usikker levering.',
          ],
        },
        {
          id: 'laste-ned-brukerveileder',
          title: 'Laste ned og bruke brukerveilederen som PDF',
          access: 'public',
          introduction: 'PDF-nedlastingen inneholder hele veiledningen for valgt tilgang.',
          steps: [
            'Åpne Brukerveileder fra venstremenyen.',
            'Velg Last ned som PDF og åpne filen fra nettleserens nedlastinger.',
            'Bruk innholdsfortegnelsen og sidetallene for å finne riktig kapittel.',
            'Se Sist oppdatert og hent en ny utgave når funksjonene i katalogen er endret.',
          ],
          result: 'Du kan lese eller skrive ut veiledningen uten å ha nettsiden åpen.',
          notes: [
            'Søkeord og valgt kapittel begrenser ikke PDF-en. Administratorens forhåndsvisning påvirker også innholdet i nedlastingen.',
            'PDF-en er en tekstbasert veiledning og inneholder ikke brukerens faktiske systemregistreringer.',
          ],
        },
      ],
    },
  ]
}
