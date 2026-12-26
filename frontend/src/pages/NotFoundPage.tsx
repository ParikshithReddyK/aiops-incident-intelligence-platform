import { ArrowLeft } from 'lucide-react'
import { Link } from 'react-router'

import { PageHeading } from '../components/PageHeading'

export function NotFoundPage() {
  return (
    <>
      <PageHeading
        title="Page not found"
        description="The requested application page does not exist."
      />

      <Link className="secondary-button" to="/">
        <ArrowLeft size={16} aria-hidden="true" />
        Return to overview
      </Link>
    </>
  )
}
