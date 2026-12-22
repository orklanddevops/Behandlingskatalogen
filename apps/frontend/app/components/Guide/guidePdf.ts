import { PDFDocument, PDFFont, PDFPage, StandardFonts, rgb } from 'pdf-lib'
import { IGuideChapter, guideUpdated, previousGuideUrl } from './guideContent'

/** Export only the already filtered guide. No user records or network requests are included. */
export async function createGuidePdf(chapters: IGuideChapter[], audience: string, origin: string) {
  const pdf = await PDFDocument.create()
  pdf.setTitle('Brukerveiledning - Behandlingskatalogen')
  pdf.setAuthor('Orkland kommune')
  pdf.setSubject('Veiledning tilpasset ' + audience)
  const regular = await pdf.embedFont(StandardFonts.Helvetica)
  const bold = await pdf.embedFont(StandardFonts.HelveticaBold)
  const width = 595.28,
    height = 841.89,
    margin = 48,
    bottom = 60
  const ink = rgb(0.1, 0.15, 0.12),
    accent = rgb(0.12, 0.3, 0.22)
  let page: PDFPage
  let y = height - margin
  const newPage = (label: string) => {
    page = pdf.addPage([width, height])
    y = height - 78
    page.drawText('BEHANDLINGSKATALOGEN | ORKLAND KOMMUNE', {
      x: margin,
      y: height - 35,
      size: 8,
      font: bold,
      color: accent,
    })
    page.drawText(label, { x: margin, y: height - 49, size: 8, font: regular, color: ink })
  }
  const ensure = (space: number) => {
    if (y - space < bottom) newPage('Brukerveiledning - ' + audience)
  }
  const wrap = (text: string, font: PDFFont, size: number, max: number) => {
    const lines: string[] = []
    let line = ''
    for (const word of text.split(/\s+/)) {
      const parts: string[] = []
      let part = ''
      for (const char of word) {
        if (font.widthOfTextAtSize(part + char, size) > max && part) {
          parts.push(part)
          part = ''
        }
        part += char
      }
      if (part) parts.push(part)
      for (const piece of parts) {
        const candidate = line ? line + ' ' + piece : piece
        if (line && font.widthOfTextAtSize(candidate, size) > max) {
          lines.push(line)
          line = piece
        } else line = candidate
      }
    }
    if (line) lines.push(line)
    return lines
  }
  const text = (value: string, size = 10.5, font = regular, indent = 0) => {
    const lines = wrap(value, font, size, width - margin * 2 - indent)
    const blockHeight = lines.length * size * 1.5 + 7
    if (blockHeight <= height - 78 - bottom) ensure(blockHeight)
    for (const line of lines) {
      ensure(size * 1.5)
      page.drawText(line, { x: margin + indent, y, size, font, color: ink })
      y -= size * 1.5
    }
    y -= 7
  }
  const heading = (value: string, size = 15, following?: string) => {
    const titleHeight = wrap(value, bold, size, width - margin * 2).length * size * 1.5 + 7
    const followingHeight = following
      ? wrap(following, regular, 10.5, width - margin * 2).length * 10.5 * 1.5 + 14
      : 45
    ensure(titleHeight + followingHeight)
    text(value, size, bold)
  }
  newPage('Brukerveiledning')
  text('Brukerveiledning', 26, bold)
  text('Behandlingskatalogen', 20, bold)
  text('Orkland kommune', 13)
  y -= 15
  text('Tilpasset tilgang: ' + audience, 11, bold)
  text('Sist oppdatert: ' + guideUpdated)
  text(
    'Denne utgaven inneholder emnene som er tilgjengelige for valgt tilgang. Tilganger og arbeidsmodus i katalogen endres ikke av veiledningen.'
  )
  text('PDF-en omfatter hele utvalget, uavhengig av søkeord og kapittel på nettsiden.')
  text('Les oppdatert veiledning på ' + new URL('/veileder', origin).href)
  newPage('Innhold')
  heading('Innhold', 21)
  const indexLines = chapters.map((chapter) => {
    const lines = wrap(chapter.title, regular, 11, width - margin * 2 - 65)
    ensure(lines.length * 16.5 + 10)
    const indexPage = page
    const indexY = y
    for (const line of lines) {
      page.drawText(line, { x: margin, y, size: 11, font: regular, color: ink })
      y -= 16.5
    }
    y -= 10
    return { slug: chapter.slug, y: indexY, page: indexPage }
  })
  const chapterPages = new Map<string, number>()
  for (const chapter of chapters) {
    newPage(chapter.title)
    chapterPages.set(chapter.slug, pdf.getPageCount())
    heading(chapter.title, 21, chapter.summary)
    text(chapter.summary, 11)
    text('Sist oppdatert: ' + chapter.updated, 9)
    for (const article of chapter.articles) {
      const bodyWidth = width - margin * 2
      const blockHeight = (value: string, size: number, font: PDFFont, indent = 0) =>
        wrap(value, font, size, bodyWidth - indent).length * size * 1.5 + 7
      const articleHeight =
        12 +
        blockHeight(article.title, 15, bold) +
        blockHeight(article.introduction, 10.5, regular) +
        article.steps.reduce(
          (total, step, index) => total + blockHeight(index + 1 + '. ' + step, 10.5, regular, 10),
          0
        ) +
        blockHeight('Etterpå: ' + article.result, 10.5, bold) +
        (article.notes ?? []).reduce(
          (total, note) => total + blockHeight('- ' + note, 10, regular, 10),
          0
        )
      if (articleHeight <= height - 78 - bottom) ensure(articleHeight)
      y -= 12
      heading(article.title, 15, article.introduction)
      text(article.introduction)
      article.steps.forEach((step, index) => text(index + 1 + '. ' + step, 10.5, regular, 10))
      text('Etterpå: ' + article.result, 10.5, bold)
      article.notes?.forEach((note) => text('- ' + note, 10, regular, 10))
    }
  }
  newPage('Tidligere veiledning og hjelp')
  heading('Tidligere veiledning og hjelp', 20)
  text(
    'Den tidligere veiledningen er fortsatt tilgjengelig. Innhold og skjermbilder kan avvike fra dagens løsning.'
  )
  text(previousGuideUrl)
  text(
    'Kontakt systemansvarlig i Orkland kommune hvis du trenger hjelp med tilgang eller registreringer.'
  )
  for (const item of indexLines)
    item.page.drawText('Side ' + chapterPages.get(item.slug), {
      x: width - margin - 48,
      y: item.y,
      size: 10,
      font: regular,
      color: ink,
    })
  const pages = pdf.getPages()
  pages.forEach((entry, index) => {
    entry.drawLine({
      start: { x: margin, y: 42 },
      end: { x: width - margin, y: 42 },
      thickness: 0.5,
      color: rgb(0.7, 0.75, 0.7),
    })
    entry.drawText('Tilpasset tilgang: ' + audience, {
      x: margin,
      y: 28,
      size: 8,
      font: regular,
      color: ink,
    })
    entry.drawText(index + 1 + ' / ' + pages.length, {
      x: width - margin - 35,
      y: 28,
      size: 8,
      font: regular,
      color: ink,
    })
  })
  return pdf.save()
}
