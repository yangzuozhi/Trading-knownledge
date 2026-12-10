import { get } from '@/utils/request'

export interface TextbookTickets {
  textbookId: number
  title: string
  contentType: string
  hasFile: boolean
  fileName?: string
  ext?: string
  mime?: string
  source?: 'self' | 'material'
  contentUrl?: string
  previewUrl?: string
  convertible: boolean
  reason?: string
}

export function textbookTickets(id: number) {
  return get<TextbookTickets>(`/media/textbook/${id}/tickets`)
}
