import ConceptDetail from '@/components/Concept/ConceptDetail'

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  return <ConceptDetail key={id} id={id} />
}
