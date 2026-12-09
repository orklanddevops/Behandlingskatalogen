'use client'

import { BodyLong, Heading, Link, List } from '@navikt/ds-react'

export default function Veileder() {
  return (
    <main className='max-w-3xl space-y-6'>
      <Heading size='xlarge' level='1'>
        Veileder for Orkland kommune
      </Heading>
      <BodyLong>
        Databehandlingskatalogen gir oversikt over kommunens databehandling av personopplysninger.
        Bruk katalogen til å dokumentere hva opplysningene brukes til, hvem som har ansvar, og
        hvordan de håndteres.
      </BodyLong>
      <section className='space-y-3'>
        <Heading size='medium' level='2'>
          Kom i gang
        </Heading>
        <List as='ol'>
          <List.Item>
            Velg Databehandlinger i menyen for å finne eller opprette en databehandling.
          </List.Item>
          <List.Item>
            Beskriv formål, ansvar, opplysningstyper, systemer og behandlingsgrunnlag.
          </List.Item>
          <List.Item>
            Registrer eventuelle eksterne parter, databehandlere og utleveringer.
          </List.Item>
          <List.Item>
            Kontroller dokumentasjonen, og hold den oppdatert når databehandlingen endres.
          </List.Item>
        </List>
      </section>
      <section className='space-y-3'>
        <Heading size='medium' level='2'>
          Trenger du hjelp?
        </Heading>
        <BodyLong>
          Kontakt systemansvarlig i Orkland kommune for spørsmål om tilgang, dokumentasjon eller
          endringer i katalogen.
        </BodyLong>
        <Link
          href='https://orklanddevops.github.io/orkata/behandlingskatalog'
          target='_blank'
          rel='noopener noreferrer'
        >
          Fullstendig veiledning til Behandlingskatalogen
        </Link>
      </section>
    </main>
  )
}
