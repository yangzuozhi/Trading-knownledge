import { get, post, put, del } from '@/utils/request'

export interface MemberFieldDef {
  id?: number
  fieldKey: string
  fieldName: string
  fieldType: 'text' | 'textarea' | 'select' | 'number' | 'date' | 'image'
  options?: string | null
  placeholder?: string | null
  required?: number
  showRegister?: number
  enabled?: number
  sortNo?: number
  system?: number
  remark?: string | null
}

/** 扩展档案值（按会员） */
export interface MemberFieldValue {
  fieldId: number
  fieldKey: string
  fieldName: string
  fieldType: MemberFieldDef['fieldType']
  options?: string | null
  placeholder?: string | null
  required?: number
  value: string | null
}

export function listFields() {
  return get<MemberFieldDef[]>('/member-fields')
}

/** 启用字段（公开，注册页渲染用） */
export function enabledFields(registerOnly = false) {
  return get<MemberFieldDef[]>('/member-fields/enabled', { registerOnly })
}

export function createField(body: MemberFieldDef) {
  return post<MemberFieldDef>('/member-fields', body as any)
}

export function updateField(id: number, body: Partial<MemberFieldDef>) {
  return put<void>(`/member-fields/${id}`, body as any)
}

export function deleteField(id: number) {
  return del<void>(`/member-fields/${id}`)
}

/** 会员扩展档案值 */
export function memberFieldValues(memberId: number) {
  return get<MemberFieldValue[]>(`/members/${memberId}/fields`)
}

export function saveMemberFieldValues(memberId: number, values: Record<string, string>) {
  return put<{ saved: number }>(`/members/${memberId}/fields`, values)
}
