import { notFound } from 'next/navigation'
import Guide from '@/components/Guide/Guide'
import { guideChapters } from '@/components/Guide/guideContent'

export function generateStaticParams() {
  return guideChapters.map(({ slug }) => ({ chapter: slug }))
}
export default async function Page({ params }: { params: Promise<{ chapter: string }> }) {
  const { chapter } = await params
  if (!guideChapters.some((item) => item.slug === chapter)) notFound()
  return <Guide chapterSlug={chapter} />
}
