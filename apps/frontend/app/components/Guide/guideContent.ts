import { additionalProcessArticles, createAdditionalGuideChapters } from './guideAdditionalContent'

export type TGuideAudience = 'public' | 'signedIn' | 'write' | 'super' | 'admin'
export interface IGuideAccess {
  signedIn: boolean
  write: boolean
  super: boolean
  admin: boolean
}
export interface IGuideArticle {
  id: string
  title: string
  access: TGuideAudience
  introduction: string
  steps: string[]
  result: string
  notes?: string[]
}
export interface IGuideChapter {
  slug: string
  title: string
  summary: string
  updated: string
  access: TGuideAudience
  articles: IGuideArticle[]
}
export const previousGuideUrl = 'https://orklanddevops.github.io/orkata/behandlingskatalog'
export const guideUpdated = '2026-12-22'

export function mayReadGuide(access: IGuideAccess, audience: TGuideAudience): boolean {
  switch (audience) {
    case 'public':
      return true
    case 'signedIn':
      return access.signedIn
    case 'write':
      return access.signedIn && access.write
    case 'super':
      return access.signedIn && (access.super || access.admin)
    case 'admin':
      return access.signedIn && access.admin
  }
}

const coreGuideChapters: IGuideChapter[] = [
  {
    slug: 'kom-i-gang',
    title: 'Kom i gang',
    access: 'public',
    updated: guideUpdated,
    summary: 'Finn frem i katalogen, logg inn og forstå hva tilgangen din betyr.',
    articles: [
      {
        id: 'finne-informasjon',
        title: 'Finne informasjon i katalogen',
        access: 'public',
        introduction:
          'Behandlingskatalogen beskriver hvordan kommunen behandler personopplysninger, hvilke systemer som brukes og hvem som har ansvar.',
        steps: [
          'Velg Behandlinger eller Systemer i venstremenyen for å åpne en oversikt.',
          'Bruk søkefeltet øverst for å finne registreringer. Velg et relevant treff for å åpne opplysningene.',
          'Bruk lenkene i en registrering for å følge koblinger til andre deler av katalogen.',
        ],
        result: 'Du kan lese informasjonen som er tilgjengelig for din tilgang.',
        notes: [
          'En behandling beskriver en aktivitet med personopplysninger. Et system er et verktøy som kan brukes i flere behandlinger.',
        ],
      },
      {
        id: 'innlogging',
        title: 'Logge inn',
        access: 'public',
        introduction:
          'Innlogging gir tilgang til personlige oversikter og informasjon som krever en brukerkonto.',
        steps: [
          'Velg Logg inn øverst på siden.',
          'Fullfør innloggingen med kommunens Microsoft-konto.',
          'Åpne Min side i venstremenyen når innloggingen er fullført.',
        ],
        result:
          'Innhold og tilgjengelige handlinger følger tilgangen som er knyttet til kontoen din.',
        notes: [
          'Hvis innlogging eller tilgang ikke fungerer, kontakt systemansvarlig. Ikke legg passord eller innloggingskoder inn i registreringene.',
        ],
      },
      {
        id: 'tilgang-og-ansvar',
        title: 'Forstå tilgang og systemroller',
        access: 'signedIn',
        introduction:
          'Tilgangsrollen bestemmer hvilke handlinger du kan gjøre. Systemroller bestemmer hvilke registreringer og oppgaver som er relevante for deg.',
        steps: [
          'Bruk Min side for å se systemene du er knyttet til som systemeier, systemadministrator, superbruker eller ressursperson på IT.',
          'Se etter redigeringsknapper når du skal endre en registrering. At du er systemeier gir ikke automatisk skrivetilgang.',
          'Kontakt administrator hvis du mangler en tilgang du trenger i arbeidet.',
        ],
        result: 'Du vet forskjellen på oppfølgingsansvar og tillatelse til å endre opplysninger.',
        notes: [
          'Superbruker på et system er en systemrolle. Tilgangsrollen Super er en egen rettighet i Behandlingskatalogen.',
          'Veilederen følger også valgt arbeidsmodus. Hvis du har tilgang til flere moduser, velg riktig modus i toppfeltet før du fortsetter.',
        ],
      },
      {
        id: 'arbeidsmodus',
        title: 'Velge arbeidsmodus',
        access: 'write',
        introduction:
          'Hvis du har valg for tilgangsmodus i toppfeltet, kan du velge hvordan du arbeider i katalogen.',
        steps: [
          'Åpne valget Tilgangsmodus i toppfeltet, hvis det er tilgjengelig for kontoen din.',
          'Velg Les for å lese, eller Skriv for å bruke redigeringshandlingene du har tilgang til.',
          'Veilederen tilpasser innholdet når du bytter modus. Bytt tilbake til Skriv når du skal gjøre endringer.',
        ],
        result: 'Knappene og veiledningen følger valgt arbeidsmodus.',
        notes: [
          'Valg av modus tildeler ingen nye rettigheter. Administrasjon krever riktig tilgangsrolle og modus.',
        ],
      },
      {
        id: 'administratormodus',
        title: 'Bruke administratormodus',
        access: 'super',
        introduction:
          'Tilgangsrollene Super og Admin kan ha flere valg i Admin-menyen enn brukere med ordinær skrivetilgang.',
        steps: [
          'Velg Admin i Tilgangsmodus når du skal bruke administrasjonshandlingene dine.',
          'Åpne Admin-menyen og velg funksjonen du skal bruke.',
          'Velg Les når du ønsker en visning uten redigeringshandlinger.',
        ],
        result: 'Du bruker administrasjonsfunksjonene som kontoen din har tilgang til.',
        notes: [
          'Super og Admin har ulike rettigheter. At et menyvalg vises, betyr ikke at alle handlinger på siden er tillatt.',
        ],
      },
    ],
  },
  {
    slug: 'min-side',
    title: 'Min side og Mine oppgaver',
    access: 'signedIn',
    updated: guideUpdated,
    summary: 'Se egne tilknytninger, følg opp oppgaver og velg personlig e-postvarsling.',
    articles: [
      {
        id: 'egne-registreringer',
        title: 'Finne dine systemer og tilknyttede registreringer',
        access: 'signedIn',
        introduction:
          'Min side samler informasjon basert på personrollene som er registrert på systemene.',
        steps: [
          'Velg Min side i venstremenyen.',
          'Bruk fanene Mine oppgaver, Systemer, Behandlinger og Databehandlere og leverandører.',
          'Velg Min rolle for å avgrense oversikten. Velg Alle mine roller for å vise hele utvalget.',
          'Åpne en registrering fra lenken i oversikten.',
        ],
        result:
          'Du finner systemene og de tilknyttede registreringene som er relevante for dine roller.',
        notes: [
          'Hvis oversikten er tom eller mangler et system, må personkoblingen under Systemansvar kontrolleres. Rollefilteret gjelder alle fire fanene.',
        ],
      },
      {
        id: 'oppfolging',
        title: 'Følge opp Mine oppgaver',
        access: 'signedIn',
        introduction:
          'Oppgavene beregnes fra registreringene og oppdateres når forholdet som trenger oppfølging er rettet.',
        steps: [
          'Åpne fanen Mine oppgaver på Min side.',
          'Bruk Oppgavetype for å vise for eksempel revisjoner, manglende systemeier eller personkoblinger som må oppdateres.',
          'Les frist, prioritet og forklaringen på din rolle. Forfalt markerer at revisjonsfristen er passert.',
          'Åpne lenken til registreringen. Rett opplysningene hvis du har skrivetilgang, eller kontakt en ansvarlig som kan hjelpe.',
        ],
        result:
          'Oppgaven forsvinner fra oversikten når årsaken er rettet og oversikten hentes på nytt.',
        notes: [
          'Systemeier og systemadministrator har oppfølgingsansvar. Superbrukere og ressurspersoner på IT kan få informasjon om oppgaver som berører systemene deres.',
          'Oppgaver kan være felles for flere ansvarlige. Å lese en oppgave markerer den ikke som utført.',
        ],
      },
      {
        id: 'epostvarsling',
        title: 'Slå på eller av e-postvarsling',
        access: 'signedIn',
        introduction:
          'Du kan selv velge å motta en ukentlig oppsummering av åpne oppgaver du har oppfølgingsansvar for.',
        steps: [
          'Åpne Min side og fanen Mine oppgaver.',
          'Bruk i-ikonet ved Ønsker e-postvarsling for å lese status og informasjon om e-postadressen.',
          'Kryss av Ønsker e-postvarsling for å melde deg på. Valget lagres med en gang.',
          'Fjern avkrysningen for å melde deg av. Avmelding er også mulig når felles utsending er satt på pause.',
        ],
        result:
          'Når oppsettet er aktivt, sendes oppsummering normalt mandag kl. 08.00. Det sendes ingen tomme oppsummeringer.',
        notes: [
          'Påmelding er deaktivert frem til administrator har satt opp, testet og bekreftet e-postutsending.',
          'Oppsummeringen gjelder alle oppgavene du har oppfølgingsansvar for, uavhengig av rollefilteret på nettsiden. Mottakeradressen kontrolleres i Entra ID.',
          'Hvis lagringen feiler, beholdes forrige valg. Les feilmeldingen og prøv igjen.',
        ],
      },
      {
        id: 'felles-epostoppsett',
        title: 'Klargjøre e-post og følge opp oppgaver uten ansvarlig',
        access: 'admin',
        introduction:
          'Personlig påmelding blir først tilgjengelig når felles e-postoppsett er bekreftet.',
        steps: [
          'Åpne Admin og Innstillinger.',
          'Lagre avsender og eventuelle svaropplysninger under Microsoft Graph. Graph-tilgang og applikasjonsinnlogging må være konfigurert på serveren.',
          'Velg Send testmelding til meg. Når meldingen har kommet frem, velger du Bekreft mottak og aktiver.',
          'Se Oppgaver uten ansvarlig på samme side, og åpne systemene som trenger registrert eller oppdatert ansvarlig.',
        ],
        result:
          'Brukerne kan selv melde seg på når oppsettet er aktivert. Ingen brukere blir automatisk påmeldt.',
        notes: [
          'Aksept fra Graph er ikke en leveringsbekreftelse. Bekreft mottak først når testmeldingen faktisk har kommet frem. Endring av avsender eller autentisering krever ny test.',
        ],
      },
    ],
  },
  {
    slug: 'systemer',
    title: 'Systemer',
    access: 'public',
    updated: guideUpdated,
    summary: 'Finn et system, forstå fanene og hold informasjon og systemansvar oppdatert.',
    articles: [
      {
        id: 'finne-system',
        title: 'Finne et system og behandlingene det brukes i',
        access: 'public',
        introduction:
          'Systemoversikten inneholder registrerte apper/applikasjoner, systemer og tjenester.',
        steps: [
          'Velg Systemer i venstremenyen eller søk etter systemets navn i det globale søkefeltet.',
          'Åpne systemet ved å velge navnet.',
          'Bruk fanen Behandlinger for å se registrerte behandlinger som er koblet til systemet.',
          'Bruk fanen Opplysningstyper for å se opplysningstyper systemet er registrert som master for.',
        ],
        result: 'Du ser hvilke registreringer som er knyttet til systemet.',
        notes: [
          'Logg inn for å se ansvar og kontaktpersoner. Enkelte faner krever innlogging for å vise innholdet.',
        ],
      },
      {
        id: 'lese-systeminformasjon',
        title: 'Forstå fanene på et system',
        access: 'signedIn',
        introduction: 'Hver fane samler en bestemt del av dokumentasjonen for systemet.',
        steps: [
          'Åpne Systemansvar for systemeier, systemadministratorer, superbrukere, ressurspersoner på IT og kontaktopplysninger.',
          'Åpne Systeminformasjon for leverandører, avtaler og ROS, antall brukere og kritikalitet.',
          'Åpne Økonomi for registrerte kostnader, avtaleopplysninger og oppsigelsespremisser.',
          'Åpne Tilgjengelighetserklæring for registrert relevans og vurderinger i sjekklisten.',
        ],
        result: 'Du finner riktig del av dokumentasjonen uten å måtte åpne et redigeringsskjema.',
        notes: [
          'Ikke registrert betyr at opplysningen mangler. Det betyr ikke nødvendigvis at forholdet er vurdert.',
        ],
      },
      {
        id: 'finne-mangler',
        title: 'Finne systemer som mangler ansvarlige',
        access: 'signedIn',
        introduction: 'Filtrene i systemoversikten kan brukes til å planlegge oppfølging.',
        steps: [
          'Velg Systemer i venstremenyen.',
          'Velg Uten systemeier eller Uten systemadministrator i Filtrer systemer. Systemer uten registrert systeminformasjon tas også med.',
          'Velg Systemeier må følges opp for å se treff på deaktiverte eller bekreftet slettede eierkontoer.',
          'Les eventuelle meldinger om at kontokontrollen er deaktivert eller utdatert. Velg Alle systemer for å nullstille filteret.',
        ],
        result: 'Oversikten viser systemer som samsvarer med valgt filter.',
        notes: [
          'Kontostatus bygger på siste kontroll mot Entra ID. Tekniske oppslagsfeil er ikke i seg selv bevis på at en konto er slettet.',
        ],
      },
      {
        id: 'redigere-systemansvar',
        title: 'Registrere eller endre systemansvar',
        access: 'write',
        introduction:
          'Velg ansatte fra personoppslaget slik at registreringen får riktig personkobling.',
        steps: [
          'Åpne systemet og fanen Systemansvar.',
          'Velg Rediger systemansvar.',
          'Søk etter navn eller e-post med minst tre tegn, og velg personen fra søkeresultatene. Det kan registreres én systemeier og flere systemadministratorer, superbrukere og ressurspersoner på IT.',
          'Kontroller ansvarlig enhet, brukerstøtte, nødkontakt og eventuelle merknader.',
          'Kryss av Jeg har kontrollert at informasjonen er oppdatert når du faktisk har kontrollert opplysningene, og velg Lagre.',
        ],
        result: 'De nye koblingene brukes i Min side og i oppfølgingen av systemansvar.',
        notes: [
          'Hvis en annen bruker har lagret samtidig, må du hente siste versjon før du lagrer igjen. Avbryt forkaster endringene i skjemaet.',
        ],
      },
      {
        id: 'redigere-systeminformasjon',
        title: 'Oppdatere øvrig systeminformasjon',
        access: 'write',
        introduction: 'Rediger opplysningene i fanen de tilhører.',
        steps: [
          'Åpne Systeminformasjon, Økonomi eller Tilgjengelighetserklæring på systemet.',
          'Velg redigeringsknappen for den aktuelle fanen.',
          'Oppdater relevante felt. Bruk leverandør- og dokumentvalgene der informasjonen skal kobles til eksisterende registreringer.',
          'Velg Lagre. Kontroller at opplysningene vises riktig etter lagring.',
        ],
        result: 'Dokumentasjonen for den valgte fanen er oppdatert.',
        notes: [
          'I Tilgjengelighetserklæring velger du relevans og type løsning før du fyller ut den aktuelle sjekklisten. Ikke sjekket er forskjellig fra en vurdering med svaret Nei.',
        ],
      },
      {
        id: 'opprette-system',
        title: 'Legge til et nytt system',
        access: 'admin',
        introduction:
          'Selve systemoppføringen opprettes i kodeverket. Ansvar og øvrige opplysninger fylles ut på systemets side.',
        steps: [
          'Åpne Admin og Administrering av kodeverk.',
          'Velg Datasystemer og applikasjoner, og velg Legg til ny.',
          'Fyll ut navn, beskrivelse og type: app/applikasjon, system eller tjeneste. Nye systemer får automatisk system-ID.',
          'Lagre oppføringen. Finn deretter systemet under Systemer og fyll ut Systemansvar og øvrig systeminformasjon.',
        ],
        result:
          'Systemet kan kobles til behandlinger og få egne ansvars- og dokumentasjonsopplysninger.',
        notes: [
          'Søk etter systemet først for å unngå dobbeltregistrering. Eksisterende ID-er endres ikke ved opprettelse av nye systemer.',
        ],
      },
    ],
  },
  {
    slug: 'behandlinger',
    title: 'Behandlinger',
    access: 'public',
    updated: guideUpdated,
    summary: 'Les og dokumenter behandlinger, legg til hjemler og gjennomfør revisjon.',
    articles: [
      {
        id: 'lese-behandling',
        title: 'Finne og lese en behandling',
        access: 'public',
        introduction:
          'En behandling samler dokumentasjon om en aktivitet der personopplysninger brukes.',
        steps: [
          'Velg Behandlinger i venstremenyen eller søk etter behandlingen i det globale søkefeltet.',
          'Åpne behandlingen og les navn, formål, status og behandlingsnummer.',
          'Se hvilke systemer, ansvarlige, opplysningstyper og eventuelle eksterne parter som er koblet til behandlingen.',
          'Se behandlingsgrunnlaget. Lovnavn og paragraf kan ha lenker til Lovdata som åpnes i en ny fane.',
        ],
        result: 'Du får oversikt over hva behandlingen gjelder og hvordan den er dokumentert.',
        notes: [
          'Ferdig dokumentert beskriver statusen på registreringen. Det erstatter ikke virksomhetens faglige og juridiske vurderinger.',
        ],
      },
      {
        id: 'opprette-behandling',
        title: 'Opprette en behandling',
        access: 'write',
        introduction: 'Undersøk først om behandlingen allerede er registrert.',
        steps: [
          'Velg Behandlinger og Opprett ny behandling.',
          'Fyll ut navn, formål og relevante ansvarsfelt. Velg overordnet behandlingsaktivitet og systemer der det er aktuelt.',
          'Fyll ut behandlingsgrunnlag og relevante opplysninger om personopplysninger, parter og dokumentasjon.',
          'Velg Under arbeid når dokumentasjonen ikke er fullført, eller Ferdig dokumentert når den er kontrollert.',
          'Velg Lagre. Hvis skjemaet viser feil, bruk feiloversikten for å gå til feltene som må rettes.',
        ],
        result:
          'Behandlingen blir registrert og kan dokumenteres videre med opplysningstyper og koblinger.',
        notes: [
          'Overordnet behandlingsaktivitet er et valg av aktivitet/formål i kodeverket. Ikke legg til grunn at dette automatisk kopierer eller arver informasjon fra en annen behandling.',
        ],
      },
      {
        id: 'redigere-behandling',
        title: 'Redigere en eksisterende behandling',
        access: 'write',
        introduction:
          'Hold registreringen oppdatert når formål, ansvar, systemer eller andre forhold endres.',
        steps: [
          'Åpne behandlingen og velg redigeringshandlingen for behandlingen.',
          'Oppdater feltene som er endret, og kontroller koblinger til systemer, parter og opplysningstyper.',
          'Kontroller status før du velger Lagre.',
          'Les den lagrede registreringen for å kontrollere at endringene ble riktige.',
        ],
        result: 'Registreringen gjenspeiler de nye opplysningene.',
        notes: [
          'En vanlig redigering flytter ikke automatisk en eksisterende revisjonsfrist. Bruk bekreftet gjennomgang når du har kontrollert hele behandlingen.',
        ],
      },
      {
        id: 'hjemler',
        title: 'Legge til lover og forskrifter i et behandlingsgrunnlag',
        access: 'write',
        introduction: 'Et behandlingsgrunnlag kan ha flere supplerende hjemler.',
        steps: [
          'Åpne behandlingen for redigering, og finn Behandlingsgrunnlag for hele behandlingen.',
          'Legg til eller rediger behandlingsgrunnlaget og velg relevant grunnlag i artikkel 6 eller artikkel 9.',
          'Når grunnlaget krever supplerende hjemmel, velg Legg til lov eller forskrift. Søk i Lov eller forskrift og velg riktig oppføring.',
          'Fyll inn paragraf og forklaring. Legg til flere lover eller forskrifter ved behov. Bruk blyanten for å redigere og søppelbøtten for å fjerne en hjemmel fra grunnlaget.',
          'Velg Legg til eller Oppdater i delskjemaet, og velg deretter Lagre i behandlingsskjemaet.',
        ],
        result:
          'GDPR-grunnlaget står på egen linje, og hver lov eller forskrift vises sammen med paragraf og forklaring.',
        notes: [
          'Å fjerne en hjemmel fra en behandling sletter ikke loven fra kodeverket. Kontakt administrator hvis loven eller forskriften mangler i valget.',
        ],
      },
      {
        id: 'revidere-behandling',
        title: 'Gjennomføre og bekrefte en revisjon',
        access: 'write',
        introduction:
          'Revisjon innebærer å kontrollere dokumentasjonen, også når opplysningene fortsatt er riktige.',
        steps: [
          'Åpne behandlingen, for eksempel fra Mine oppgaver. Se Sist revidert, Neste revisjonsfrist og eventuell begrunnelse for revidering.',
          'Kontroller formål, systemer, ansvar, opplysningstyper, behandlingsgrunnlag og øvrig dokumentasjon. Rett opp feil.',
          'Velg Ferdig dokumentert når gjennomgangen er fullført. For en allerede ferdig dokumentert behandling bruker du avkrysningen som begynner med Jeg har gjennomgått behandlingen.',
          'Velg Lagre, og kontroller datoene for Sist revidert og Neste revisjonsfrist.',
        ],
        result:
          'Bekreftet gjennomgang registrerer dagens dato og beregner ny frist etter felles revisjonsintervall.',
        notes: [
          'Standardintervallet er 12 måneder. Administrator kan endre intervallet; eksisterende frister beholdes. Når fristen passeres, settes behandlingen automatisk til Trenger revidering ved neste fristkontroll.',
        ],
      },
      {
        id: 'be-om-revisjon',
        title: 'Be om revidering av behandlinger',
        access: 'super',
        introduction: 'Super og Admin kan registrere behov for revidering fra administrasjonen.',
        steps: [
          'Åpne Admin-menyens valg for revidering.',
          'Velg behandlingene som skal følges opp, og skriv en konkret begrunnelse.',
          'Kontroller utvalget før du bekrefter handlingen.',
        ],
        result: 'De valgte behandlingene markeres med behov for revidering.',
        notes: [
          'Personlig ukesoppsummering krever at mottakeren har oppfølgingsansvar via et tilknyttet system og selv har meldt seg på. Markering av revisjonsbehov garanterer ikke at noen får e-post.',
        ],
      },
    ],
  },
]

export const guideChapters: IGuideChapter[] = [
  ...coreGuideChapters.map((chapter) =>
    chapter.slug === 'behandlinger'
      ? { ...chapter, articles: [...chapter.articles, ...additionalProcessArticles] }
      : chapter
  ),
  ...createAdditionalGuideChapters(guideUpdated),
]

export function visibleGuideChapters(access: IGuideAccess): IGuideChapter[] {
  return guideChapters
    .filter((chapter) => mayReadGuide(access, chapter.access))
    .map((chapter) => ({
      ...chapter,
      articles: chapter.articles.filter((article) => mayReadGuide(access, article.access)),
    }))
}
export function searchGuide(chapters: IGuideChapter[], query: string) {
  const terms = query.trim().toLocaleLowerCase('nb-NO').split(/\s+/).filter(Boolean)
  if (!terms.length) return []
  return chapters.flatMap((chapter) =>
    chapter.articles
      .filter((article) => {
        const text = [
          chapter.title,
          article.title,
          article.introduction,
          ...article.steps,
          article.result,
          ...(article.notes ?? []),
        ]
          .join(' ')
          .toLocaleLowerCase('nb-NO')
        return terms.every((term) => text.includes(term))
      })
      .map((article) => ({ chapter, article }))
  )
}
