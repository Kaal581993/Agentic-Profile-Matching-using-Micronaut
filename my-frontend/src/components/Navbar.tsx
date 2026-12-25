import { Activity, FileUp, GitCompare, SearchCheck, Sparkles } from 'lucide-react'
import { Link } from '@tanstack/react-router'
import ThemeToggle from './ThemeToggle'
import { useSession } from '../context/SessionContext'

const Navbar = () => {
  const { liveBackend } = useSession()

  return (
    <header className="site-header">
      <div className="site-header-inner">
        <Link to="/" className="brand">
          <span className="brand-badge" aria-hidden="true">
            <Sparkles size={18} />
          </span>
          <span>TalentMatch AI</span>
        </Link>

        <nav aria-label="Primary navigation">
          <ul className="nav-list">
            <li>
              <Link to="/" className="nav-link" activeProps={{ 'aria-current': 'page' }} activeOptions={{ exact: true }}>
                <SearchCheck size={16} aria-hidden="true" />
                <span>Screening</span>
              </Link>
            </li>
            <li>
              <Link to="/resumes" className="nav-link" activeProps={{ 'aria-current': 'page' }}>
                <FileUp size={16} aria-hidden="true" />
                <span>Resumes</span>
              </Link>
            </li>
            <li>
              <Link to="/compare" className="nav-link" activeProps={{ 'aria-current': 'page' }}>
                <GitCompare size={16} aria-hidden="true" />
                <span>Compare</span>
              </Link>
            </li>
            <li>
              <Link to="/traces" className="nav-link" activeProps={{ 'aria-current': 'page' }}>
                <Activity size={16} aria-hidden="true" />
                <span>Traces</span>
              </Link>
            </li>
          </ul>
        </nav>

        <div className="header-actions">
          <span className="mode-pill">
            {liveBackend ? 'API Online' : 'API Offline'}
          </span>
          <ThemeToggle />
        </div>
      </div>
    </header>
  )
}

export default Navbar
