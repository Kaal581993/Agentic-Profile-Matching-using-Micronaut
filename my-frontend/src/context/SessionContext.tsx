import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import {
  fetchResumes,
  fetchSessionTraces,
  sendSessionMessage,
  startScreeningSession,
  submitTextResumeApi,
  uploadResumeFilesApi,
} from '../services/apiClient'
import type {
  CandidateSummary,
  ChatMessageEntry,
  EventType,
  ExecutionTrace,
  IngestionReport,
  MatchReport,
  RankSnapshot,
} from '../types/api'
import { EMPTY_REPORT } from '../utils/scoring'

interface SessionContextValue {
  report: MatchReport
  previousSnapshot: RankSnapshot | null
  messages: ChatMessageEntry[]
  traces: ExecutionTrace[]
  resumes: CandidateSummary[]
  questionsByCandidate: Record<string, string[]>
  lastIngestion: IngestionReport | null
  liveBackend: boolean
  busy: boolean
  statusMessage: string
  runNewJd: (jdText: string) => Promise<void>
  sendMessage: (message: string, candidateIds?: string[]) => Promise<void>
  generateQuestions: (candidateId: string) => Promise<string[]>
  uploadResumeFiles: (files: File[]) => Promise<IngestionReport>
  addTextResume: (name: string, content: string) => Promise<IngestionReport>
  refreshResumes: () => Promise<void>
  refreshTraces: (eventType?: EventType) => Promise<void>
}

const SessionContext = createContext<SessionContextValue | null>(null)

const nowTime = () => new Date().toTimeString().slice(0, 8)

const toSnapshot = (report: MatchReport): RankSnapshot => ({
  iterationNumber: 1,
  criteriaSummary: report.jdSummary,
  orderedCandidates: report.evaluations.map((e, idx) => ({
    candidateId: e.candidateId,
    rank: idx + 1,
    totalScore: e.weightedScore,
    mustHaveRatio: e.mustHaveMatchRatio,
    niceToHaveRatio: e.niceToHaveMatchRatio,
    experienceScore: 0,
  })),
})

export const SessionProvider = ({ children }: { children: ReactNode }) => {
  const [report, setReport] = useState<MatchReport>(EMPTY_REPORT)
  const [previousSnapshot, setPreviousSnapshot] = useState<RankSnapshot | null>(null)
  const [messages, setMessages] = useState<ChatMessageEntry[]>([])
  const [traces, setTraces] = useState<ExecutionTrace[]>([])
  const [resumes, setResumes] = useState<CandidateSummary[]>([])
  const [questionsByCandidate, setQuestionsByCandidate] = useState<Record<string, string[]>>({})
  const [lastIngestion, setLastIngestion] = useState<IngestionReport | null>(null)
  const [liveBackend, setLiveBackend] = useState<boolean>(false)
  const [busy, setBusy] = useState<boolean>(false)
  const [statusMessage, setStatusMessage] = useState<string>('Connecting to backend API...')

  const refreshResumes = useCallback(async () => {
    try {
      const list = await fetchResumes()
      setLiveBackend(true)
      setResumes(list)
      setReport((prev) => ({ ...prev, totalScreened: list.length }))
      setStatusMessage(`${list.length} indexed resume(s) ready.`)
    } catch (err) {
      setLiveBackend(false)
      setStatusMessage(`Backend unavailable: ${err instanceof Error ? err.message : 'connection failed'}`)
    }
  }, [])

  const refreshTraces = useCallback(
    async (eventType?: EventType) => {
      if (!report.sessionId) {
        setTraces([])
        return
      }
      try {
        const rows = await fetchSessionTraces(report.sessionId, eventType)
        setLiveBackend(true)
        setTraces(rows)
      } catch (err) {
        setStatusMessage(`Failed to load traces: ${err instanceof Error ? err.message : 'unknown error'}`)
      }
    },
    [report.sessionId],
  )

  useEffect(() => {
    void refreshResumes()
  }, [refreshResumes])

  const uploadResumeFiles = async (files: File[]): Promise<IngestionReport> => {
    setBusy(true)
    setStatusMessage(`Uploading ${files.length} resume file(s)...`)
    try {
      const result = await uploadResumeFilesApi(files)
      setLiveBackend(true)
      setResumes(result.resumes)
      setReport((prev) => ({ ...prev, totalScreened: result.resumes.length }))
      setLastIngestion(result.report)
      const summary = `Ingested ${result.report.ingestedCount}, skipped ${result.report.skippedDuplicatesCount} duplicate(s), failed ${result.report.failedCount}.`
      setStatusMessage(summary)
      return result.report
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Upload failed'
      setLiveBackend(false)
      setStatusMessage(`Upload failed: ${message}`)
      throw err
    } finally {
      setBusy(false)
    }
  }

  const addTextResume = async (name: string, content: string): Promise<IngestionReport> => {
    setBusy(true)
    setStatusMessage(`Ingesting resume for ${name}...`)
    try {
      const result = await submitTextResumeApi(name, content)
      setLiveBackend(true)
      setResumes(result.resumes)
      setReport((prev) => ({ ...prev, totalScreened: result.resumes.length }))
      setLastIngestion(result.report)
      const summary = `Ingested ${result.report.ingestedCount}, skipped ${result.report.skippedDuplicatesCount} duplicate(s), failed ${result.report.failedCount}.`
      setStatusMessage(summary)
      return result.report
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Text ingestion failed'
      setLiveBackend(false)
      setStatusMessage(`Ingestion failed: ${message}`)
      throw err
    } finally {
      setBusy(false)
    }
  }

  const runNewJd = async (jdText: string) => {
    setBusy(true)
    setStatusMessage('Running 3-round screening pipeline...')
    try {
      const data = await startScreeningSession(jdText)
      setLiveBackend(true)
      setPreviousSnapshot(null)
      setQuestionsByCandidate({})
      if (data.report) {
        setReport(data.report)
      }
      setMessages([
        { id: `u-${Date.now()}`, role: 'user', intent: 'NEW_JD_SEARCH', text: jdText, timestamp: nowTime() },
        { id: `a-${Date.now() + 1}`, role: 'assistant', intent: data.intent, text: data.reply, timestamp: nowTime() },
      ])
      if (data.sessionId) {
        const rows = await fetchSessionTraces(data.sessionId)
        setTraces(rows)
      }
      setStatusMessage('Screening complete.')
    } catch (err) {
      setLiveBackend(false)
      setStatusMessage(`Screening failed: ${err instanceof Error ? err.message : 'backend error'}`)
    } finally {
      setBusy(false)
    }
  }

  const sendMessage = async (message: string, candidateIds: string[] = []) => {
    if (!report.sessionId) {
      setStatusMessage('Run an initial screening session before sending follow-ups.')
      return
    }
    setBusy(true)
    setStatusMessage('Processing recruiter message...')
    setMessages((prev) => [
      ...prev,
      { id: `u-${Date.now()}`, role: 'user', text: message, timestamp: nowTime() },
    ])
    try {
      const snapshotBefore = toSnapshot(report)
      const turn = await sendSessionMessage(report.sessionId, message, candidateIds)
      setLiveBackend(true)
      if (turn.intent === 'REFINE_REQUIREMENTS' && report.evaluations.length > 0) {
        setPreviousSnapshot(snapshotBefore)
      }
      if (turn.report) {
        setReport(turn.report)
      }
      if (turn.intent === 'GENERATE_QUESTIONS' && turn.interviewQuestions.length > 0 && candidateIds[0]) {
        setQuestionsByCandidate((prev) => ({
          ...prev,
          [candidateIds[0]]: turn.interviewQuestions,
        }))
      }
      const assistantText =
        turn.interviewQuestions.length > 0
          ? `${turn.reply}\n${turn.interviewQuestions.map((q, i) => `${i + 1}. ${q}`).join('\n')}`
          : turn.reply
      setMessages((prev) => [
        ...prev,
        {
          id: `a-${Date.now() + 1}`,
          role: 'assistant',
          intent: turn.intent,
          text: assistantText,
          timestamp: nowTime(),
        },
      ])
      const rows = await fetchSessionTraces(report.sessionId)
      setTraces(rows)
      setStatusMessage(`Turn complete (${turn.intent}).`)
    } catch (err) {
      setStatusMessage(`Message failed: ${err instanceof Error ? err.message : 'backend error'}`)
    } finally {
      setBusy(false)
    }
  }

  const generateQuestions = async (candidateId: string): Promise<string[]> => {
    if (!report.sessionId) {
      throw new Error('No active screening session.')
    }
    setBusy(true)
    try {
      const turn = await sendSessionMessage(
        report.sessionId,
        `Generate interview questions for ${candidateId}`,
        [candidateId],
      )
      setLiveBackend(true)
      setQuestionsByCandidate((prev) => ({
        ...prev,
        [candidateId]: turn.interviewQuestions,
      }))
      const rows = await fetchSessionTraces(report.sessionId)
      setTraces(rows)
      return turn.interviewQuestions
    } finally {
      setBusy(false)
    }
  }

  return (
    <SessionContext.Provider
      value={{
        report,
        previousSnapshot,
        messages,
        traces,
        resumes,
        questionsByCandidate,
        lastIngestion,
        liveBackend,
        busy,
        statusMessage,
        runNewJd,
        sendMessage,
        generateQuestions,
        uploadResumeFiles,
        addTextResume,
        refreshResumes,
        refreshTraces,
      }}
    >
      {children}
    </SessionContext.Provider>
  )
}

export const useSession = (): SessionContextValue => {
  const ctx = useContext(SessionContext)
  if (!ctx) throw new Error('useSession must be used inside SessionProvider')
  return ctx
}
