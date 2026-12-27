export function UtcTimestamp({
  value,
}: {
  value: string
}) {
  return (
    <time dateTime={value}>
      {value.replace('T', ' ').replace(/Z$/, ' UTC')}
    </time>
  )
}
