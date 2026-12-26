import { ArrowLeft, Database } from 'lucide-react'
import { Link } from 'react-router'

import { PageHeading } from '../components/PageHeading'

interface FeaturePageProps {
  title: string
  description: string
}

export function FeaturePage({
  title,
  description,
}: FeaturePageProps) {
  return (
    <>
      <PageHeading
        title={title}
        description={description}
      />

      <section className="panel feature-panel">
        <div className="empty-state">
          <span className="empty-state-icon">
            <Database size={30} aria-hidden="true" />
          </span>

          <h2>API integration pending</h2>

          <p>
            This page will display real information from
            the AIOps backend after frontend integration.
          </p>

          <Link className="secondary-button" to="/">
            <ArrowLeft size={16} aria-hidden="true" />
            Back to overview
          </Link>
        </div>
      </section>
    </>
  )
}
