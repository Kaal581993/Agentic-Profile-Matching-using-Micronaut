import type {
  CandidateSummary,
  ChatTurnResponse,
  EventType,
  ExecutionTrace,
  IngestionReport,
} from '../types/api'

const readErrorDetail = async (res: Response): Promise<string> => {
  try {
    const body = (await res.json()) as { detail?: string; message?: string; title?: string }
    return body.detail || body.message || body.title || `HTTP ${res.status}`
  } catch {
    return `HTTP ${res.status} ${res.statusText}`.trim()
  }
}

export const startScreeningSession = async (jdText: string): Promise<ChatTurnResponse> => {
  const res = await fetch('/api/sessions', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ jdText }),
  })
  if (!res.ok) {
    throw new Error(await readErrorDetail(res))
  }
  return (await res.json()) as ChatTurnResponse
}

export const sendSessionMessage = async (
  sessionId: string,
  message: string,
  candidateIds: string[] = [],
): Promise<ChatTurnResponse> => {
  const res = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}/message`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ message, candidateIds }),
  })
  if (!res.ok) {
    throw new Error(await readErrorDetail(res))
  }
  return (await res.json()) as ChatTurnResponse
}

export const fetchSessionTraces = async (
  sessionId: string,
  eventType?: EventType,
): Promise<ExecutionTrace[]> => {
  if (!sessionId) return []
  const qs = eventType ? `?eventType=${encodeURIComponent(eventType)}` : ''
  const res = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}/trace${qs}`)
  if (!res.ok) {
    throw new Error(await readErrorDetail(res))
  }
  return (await res.json()) as ExecutionTrace[]
}

export const fetchResumes = async (): Promise<CandidateSummary[]> => {
  const res = await fetch('/api/resumes')
  if (!res.ok) {
    throw new Error(await readErrorDetail(res))
  }
  return (await res.json()) as CandidateSummary[]
}

export const uploadResumeFilesApi = async (
  files: File[],
): Promise<{ report: IngestionReport; resumes: CandidateSummary[] }> => {
  const formData = new FormData()
  files.forEach((file) => formData.append('files', file))
  const res = await fetch('/api/resumes/upload', {
    method: 'POST',
    body: formData,
  })
  if (!res.ok) {
    throw new Error(await readErrorDetail(res))
  }
  const report = (await res.json()) as IngestionReport
  const resumes = await fetchResumes()
  return { report, resumes }
}

export const submitTextResumeApi = async (
  name: string,
  content: string,
): Promise<{ report: IngestionReport; resumes: CandidateSummary[] }> => {
  const res = await fetch('/api/resumes/text', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, content }),
  })
  if (!res.ok) {
    throw new Error(await readErrorDetail(res))
  }
  const report = (await res.json()) as IngestionReport
  const resumes = await fetchResumes()
  return { report, resumes }
}
