import { Link, useParams } from '@tanstack/react-router'
import { ArrowLeft, MessageSquareText } from 'lucide-react'
import { useState } from 'react'
import Badge from '../components/Badge'
import { useSession } from '../context/SessionContext'

const CandidateDetailPage = () => {
  const { candidateId } = useParams({ from: '/candidates/$candidateId' })
  const { report, questionsByCandidate, generateQuestions, busy } = useSession()
  const [error, setError] = useState('')
  const candidate = report.evaluations.find((c) => c.candidateId === candidateId)

  if (!candidate) {
    return (
      <section className="card">
        <h1>Candidate not found</h1>
        <p className="page-subtitle">No evaluation exists for ID: {candidateId}</p>
        <Link to="/" className="btn-secondary" style={{ textDecoration: 'none', marginBlockStart: '1rem' }}>
          <ArrowLeft size={16} aria-hidden="true" />
          <span>Back to Screening</span>
        </Link>
      </section>
    )
  }

  const strengths = candidate.strengths ?? []
  const gaps = candidate.gaps ?? []
  const improvementSuggestions = candidate.improvementSuggestions ?? []
  const citations = candidate.citations ?? []
  const questions = questionsByCandidate[candidate.candidateId] ?? []

  const handleGenerateQuestions = async () => {
    setError('')
    try {
      await generateQuestions(candidate.candidateId)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to generate questions.')
    }
  }

  return (
    <>
      <section className="page-header">
        <div>
          <Link to="/" className="btn-secondary" style={{ textDecoration: 'none', marginBlockEnd: '0.75rem' }}>
            <ArrowLeft size={15} aria-hidden="true" />
            <span>Back to Screening</span>
          </Link>
          <h1>{candidate.candidateName}</h1>
          <p className="page-subtitle">
            {candidate.yearsOfExperience.toFixed(1)} years experience &middot; Weighted Score{' '}
            <strong>{candidate.weightedScore.toFixed(3)}</strong> &middot; {candidate.roundReached}
          </p>
        </div>
        <Badge variant={candidate.recommendation} />
      </section>

      <div className="workspace-grid">
        <section className="card" aria-labelledby="strengths-heading">
          <h2 id="strengths-heading" className="section-title">
            Strengths &amp; Gaps
          </h2>
          <h3 style={{ fontSize: '0.92rem', margin: '0.5rem 0' }}>Verified Strengths</h3>
          <ul className="list-clean">
            {strengths.length > 0 ? (
              strengths.map((s) => <li key={s}>{s}</li>)
            ) : (
              <li>None recorded.</li>
            )}
          </ul>

          <h3 style={{ fontSize: '0.92rem', margin: '1rem 0 0.5rem' }}>Identified Gaps</h3>
          <ul className="list-clean">
            {gaps.length > 0 ? (
              gaps.map((g) => <li key={g}>{g}</li>)
            ) : (
              <li>No major gaps identified.</li>
            )}
          </ul>

          {improvementSuggestions.length > 0 && (
            <>
              <h3 style={{ fontSize: '0.92rem', margin: '1rem 0 0.5rem' }}>
                Improvement Suggestions
              </h3>
              <ul className="list-clean">
                {improvementSuggestions.map((tip) => (
                  <li key={tip}>{tip}</li>
                ))}
              </ul>
            </>
          )}
        </section>

        <section className="card" aria-labelledby="citations-heading">
          <h2 id="citations-heading" className="section-title">
            Evidence Citations
          </h2>
          <div className="candidate-list">
            {citations.length === 0 ? (
              <p className="hint">No citations recorded for this candidate.</p>
            ) : (
              citations.map((cit) => (
                <blockquote
                  key={`${cit.chunkId}-${cit.exactQuote}`}
                  className={`quote-box ${cit.verified ? '' : 'unverified'}`}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', gap: '0.5rem', marginBlockEnd: '0.35rem', flexWrap: 'wrap' }}>
                    <strong>
                      {cit.sectionName} &middot; <code>{cit.chunkId}</code>
                    </strong>
                    <Badge variant={cit.verified ? 'VERIFIED' : 'UNVERIFIED'} />
                  </div>
                  &ldquo;{cit.exactQuote}&rdquo;
                </blockquote>
              ))
            )}
          </div>
        </section>
      </div>

      <section className="card" aria-labelledby="questions-heading">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap', marginBlockEnd: '0.75rem' }}>
          <h2 id="questions-heading" className="section-title" style={{ display: 'flex', alignItems: 'center', gap: '0.45rem', margin: 0 }}>
            <MessageSquareText size={18} aria-hidden="true" />
            <span>Screening Interview Questions</span>
          </h2>
          <button type="button" className="btn-secondary" disabled={busy || !report.sessionId} onClick={() => void handleGenerateQuestions()}>
            Generate Questions
          </button>
        </div>
        {error && <p className="hint" role="alert">{error}</p>}
        {questions.length === 0 ? (
          <p className="hint">Click &ldquo;Generate Questions&rdquo; to fetch tailored screening questions from the backend.</p>
        ) : (
          <ol className="list-clean">
            {questions.map((q) => (
              <li key={q}>{q}</li>
            ))}
          </ol>
        )}
      </section>
    </>
  )
}

export default CandidateDetailPage
