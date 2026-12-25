import { RefreshCw } from 'lucide-react'
import { useState } from 'react'
import Badge from '../components/Badge'
import { useSession } from '../context/SessionContext'
import type { EventType } from '../types/api'

const EVENT_FILTERS: Array<EventType | 'ALL'> = [
  'ALL',
  'NODE_START',
  'NODE_END',
  'SECURITY_BLOCK',
  'VERIFICATION',
  'ERROR',
]

const TracesPage = () => {
  const { traces, report, refreshTraces, busy } = useSession()
  const [filter, setFilter] = useState<EventType | 'ALL'>('ALL')

  const visibleTraces = filter === 'ALL' ? traces : traces.filter((t) => t.eventType === filter)
  const totalTokens = traces.reduce((acc, t) => acc + t.promptTokens + t.completionTokens, 0)
  const securityBlocks = traces.filter((t) => t.eventType === 'SECURITY_BLOCK').length
  const verifications = traces.filter((t) => t.eventType === 'VERIFICATION').length

  return (
    <>
      <section className="page-header">
        <div>
          <h1>Persistent Execution Traces</h1>
          <p className="page-subtitle">
            Append-only audit logs from <code>GET /api/sessions/&#123;id&#125;/trace</code>
            {report.sessionId ? ` for session ${report.sessionId}` : ''}.
          </p>
        </div>
        <button
          type="button"
          className="btn-secondary"
          disabled={busy || !report.sessionId}
          onClick={() => void refreshTraces(filter === 'ALL' ? undefined : filter)}
        >
          <RefreshCw size={15} aria-hidden="true" />
          <span>Refresh Traces</span>
        </button>
      </section>

      <section className="kpi-grid" aria-label="Trace Summary">
        <div className="card">
          <div className="kpi-label">Trace Rows</div>
          <div className="kpi-value">{traces.length}</div>
          <div className="kpi-meta">Persisted in database</div>
        </div>
        <div className="card">
          <div className="kpi-label">Security Blocks</div>
          <div className="kpi-value">{securityBlocks}</div>
          <div className="kpi-meta">SECURITY_BLOCK events</div>
        </div>
        <div className="card">
          <div className="kpi-label">Verifications</div>
          <div className="kpi-value">{verifications}</div>
          <div className="kpi-meta">VERIFICATION events</div>
        </div>
        <div className="card">
          <div className="kpi-label">Audit Tokens</div>
          <div className="kpi-value">{totalTokens.toLocaleString()}</div>
          <div className="kpi-meta">Prompt + completion tokens</div>
        </div>
      </section>

      <section className="card" aria-labelledby="trace-heading">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap', marginBlockEnd: '0.75rem' }}>
          <h2 id="trace-heading" className="section-title" style={{ margin: 0 }}>
            Execution Trace Stream
          </h2>
          <div className="chip-row" style={{ margin: 0 }}>
            {EVENT_FILTERS.map((evt) => (
              <button
                key={evt}
                type="button"
                className="btn-secondary"
                aria-pressed={filter === evt}
                style={filter === evt ? { borderColor: 'var(--accent)', fontWeight: 700 } : undefined}
                onClick={() => setFilter(evt)}
              >
                {evt}
              </button>
            ))}
          </div>
        </div>

        {visibleTraces.length === 0 ? (
          <p className="hint">
            {report.sessionId
              ? 'No trace rows match this filter.'
              : 'No active screening session yet. Run a screening query to inspect live audit traces.'}
          </p>
        ) : (
          <div tabIndex={0} role="region" aria-labelledby="trace-table-caption" className="table-wrapper">
            <table className="data-table">
              <caption id="trace-table-caption">Immutable graph node &amp; guardrail execution traces</caption>
              <thead>
                <tr>
                  <th scope="col">Node</th>
                  <th scope="col">Event</th>
                  <th scope="col">Duration</th>
                  <th scope="col">Tokens</th>
                  <th scope="col">Output / Details</th>
                </tr>
              </thead>
              <tbody>
                {visibleTraces.map((tr) => (
                  <tr key={tr.traceId}>
                    <th scope="row">
                      <code>{tr.nodeName}</code>
                    </th>
                    <td data-label="Event">
                      <Badge
                        variant={
                          tr.eventType === 'SECURITY_BLOCK'
                            ? 'UNVERIFIED'
                            : tr.eventType === 'VERIFICATION'
                              ? 'BORDERLINE'
                              : 'NEUTRAL'
                        }
                        label={tr.eventType}
                      />
                    </td>
                    <td data-label="Duration">{tr.durationMs} ms</td>
                    <td data-label="Tokens">
                      {tr.promptTokens + tr.completionTokens > 0
                        ? `${tr.promptTokens} / ${tr.completionTokens}`
                        : '—'}
                    </td>
                    <td data-label="Output / Details">
                      {tr.outputSummary ?? tr.errorMessage ?? tr.inputSummary ?? '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  )
}

export default TracesPage
