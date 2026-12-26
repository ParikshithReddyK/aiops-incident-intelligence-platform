import {
  LayoutDashboard,
  FileText,
  TriangleAlert,
  BrainCircuit,
  Network,
  Activity,
} from 'lucide-react'

import type { LucideIcon } from 'lucide-react'

export interface NavigationItem {
  label: string
  path: string
  icon: LucideIcon
}

export const navigationItems: NavigationItem[] = [
  {
    label: 'Overview',
    path: '/',
    icon: LayoutDashboard,
  },
  {
    label: 'Log explorer',
    path: '/logs',
    icon: FileText,
  },
  {
    label: 'Incidents',
    path: '/incidents',
    icon: TriangleAlert,
  },
  {
    label: 'Anomaly detection',
    path: '/anomalies',
    icon: BrainCircuit,
  },
  {
    label: 'Root cause analysis',
    path: '/root-cause',
    icon: Network,
  },
  {
    label: 'Observability',
    path: '/observability',
    icon: Activity,
  },
]
