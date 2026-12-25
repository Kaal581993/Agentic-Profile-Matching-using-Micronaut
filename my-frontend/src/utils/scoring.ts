import type {
  CandidateEvaluation,
  ComparisonResult,
  MatchReport,
  ScoringWeights,
} from '../types/api'

export const DEFAULT_WEIGHTS: ScoringWeights = {
  mustHaveWeight: 0.6,
  niceToHaveWeight: 0.25,
  experienceWeight: 0.15,
}

export const EMPTY_REPORT: MatchReport = {
  sessionId: '',
  jdSummary: '',
  totalScreened: 0,
  top10Ids: [],
  evaluations: [],
  rankDeltaExplanation: '',
  generatedAt: '',
}

const round3 = (n: number) => Math.round(n * 1000) / 1000

export const buildComparison = (evaluations: CandidateEvaluation[]): ComparisonResult => {
  const snapshots = evaluations.map((e) => ({
    candidateId: e.candidateId,
    mustHaveMatchRatio: e.mustHaveMatchRatio,
    niceToHaveMatchRatio: e.niceToHaveMatchRatio,
    yearsOfExperience: e.yearsOfExperience,
    weightedScore: e.weightedScore,
    verifiedCitations: (e.citations ?? []).filter((c) => c.verified),
  }))

  const pairwiseDiffs = []
  for (let i = 0; i < snapshots.length; i += 1) {
    for (let j = i + 1; j < snapshots.length; j += 1) {
      const a = snapshots[i]
      const b = snapshots[j]
      pairwiseDiffs.push({
        candidateA: a.candidateId,
        candidateB: b.candidateId,
        mustHaveDiff: round3(a.mustHaveMatchRatio - b.mustHaveMatchRatio),
        niceToHaveDiff: round3(a.niceToHaveMatchRatio - b.niceToHaveMatchRatio),
        experienceDiff: round3(a.yearsOfExperience - b.yearsOfExperience),
        weightedScoreDiff: round3(a.weightedScore - b.weightedScore),
      })
    }
  }

  return {
    success: snapshots.length >= 2,
    message: snapshots.length >= 2 ? 'Comparison complete.' : 'Select at least 2 evaluated candidates.',
    candidates: snapshots,
    pairwiseDiffs,
  }
}

export const explainPairwise = (
  a: CandidateEvaluation,
  b: CandidateEvaluation,
  weights: ScoringWeights = DEFAULT_WEIGHTS,
): string => {
  const mustDiff = weights.mustHaveWeight * (a.mustHaveMatchRatio - b.mustHaveMatchRatio)
  const niceDiff = weights.niceToHaveWeight * (a.niceToHaveMatchRatio - b.niceToHaveMatchRatio)
  const totalDiff = a.weightedScore - b.weightedScore
  const expDiff = totalDiff - mustDiff - niceDiff
  const higher = totalDiff >= 0 ? a : b
  const lower = totalDiff >= 0 ? b : a
  return `${higher.candidateName} (${higher.weightedScore.toFixed(3)}) vs ${lower.candidateName} (${lower.weightedScore.toFixed(3)}): Net ${totalDiff >= 0 ? '+' : ''}${totalDiff.toFixed(3)} | Must-have ${mustDiff >= 0 ? '+' : ''}${mustDiff.toFixed(3)} | Nice-to-have ${niceDiff >= 0 ? '+' : ''}${niceDiff.toFixed(3)} | Experience ${expDiff >= 0 ? '+' : ''}${expDiff.toFixed(3)}.`
}
