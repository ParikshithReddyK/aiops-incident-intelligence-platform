import { Activity, ChevronRight, Server } from 'lucide-react'
import { NavLink, Outlet, useLocation } from 'react-router'

import { navigationItems } from '../navigation'
import { BackendHealthIndicator } from '../components/BackendHealthIndicator'

export function DashboardLayout() {
  const location = useLocation()

  const currentPage = navigationItems.find((item) =>
    item.path === '/'
      ? location.pathname === '/'
      : location.pathname === item.path ||
        location.pathname.startsWith(`${item.path}/`),
  )

  return (
    <div className="app-shell">
      <a className="skip-link" href="#main-content">
        Skip to content
      </a>

      <aside className="sidebar">
        <div className="brand">
          <span className="brand-icon">
            <Activity size={26} aria-hidden="true" />
          </span>

          <div>
            <p className="brand-title">AIOps</p>
            <p className="brand-subtitle">Incident Intelligence</p>
          </div>
        </div>

        <nav
          className="sidebar-navigation"
          aria-label="Main navigation"
        >
          {navigationItems.map((item) => {
            const Icon = item.icon

            return (
              <NavLink
                key={item.path}
                to={item.path}
                end={item.path === '/'}
                className={({ isActive }) =>
                  `nav-link${isActive ? ' nav-link-active' : ''}`
                }
              >
                <Icon size={19} aria-hidden="true" />
                <span>{item.label}</span>
              </NavLink>
            )
          })}
        </nav>

        <footer className="sidebar-footer">
          <Server size={16} aria-hidden="true" />
          <span>Local development</span>
        </footer>
      </aside>

      <div className="workspace">
        <header className="topbar">
          <div className="breadcrumb">
            <span>Workspace</span>
            <ChevronRight size={15} aria-hidden="true" />
            <strong>{currentPage?.label ?? 'Page not found'}</strong>
          </div>

          <div className="topbar-actions">
            <BackendHealthIndicator />
            <span className="environment-label">Development</span>
          </div>
        </header>

        <main
          id="main-content"
          className="main-content"
          tabIndex={-1}
        >
          <Outlet />
        </main>
      </div>
    </div>
  )
}
