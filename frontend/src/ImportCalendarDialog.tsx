import { useEffect, useRef, useState, type FormEvent } from 'react'
import { addCalendarFeed, syncCalendarFeed, type CalendarFeed } from './auth'

export default function ImportCalendarDialog({ userId, categories, feeds, refreshing, onClose, onAdded, onUpdated }: {
  userId: string
  categories: string[]
  feeds: CalendarFeed[]
  refreshing: boolean
  onClose: () => void
  onAdded: (feed: CalendarFeed) => void
  onUpdated: () => void
}) {
  const [operation, setOperation] = useState<{ feedId?: string } | null>(null)
  const busy = !!operation || refreshing
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  const pending = useRef(false)
  const dialog = useRef<HTMLElement>(null)
  const errorFeedback = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (error) errorFeedback.current?.focus()
  }, [error])
  useEffect(() => {
    const previousFocus = document.activeElement as HTMLElement | null
    dialog.current?.querySelector<HTMLInputElement>('input')?.focus()
    return () => previousFocus?.focus()
  }, [])

  const run = async (action: () => Promise<string>, feedId?: string) => {
    if (pending.current || refreshing) return
    pending.current = true
    setOperation({ feedId })
    setError('')
    setStatus('')
    try {
      setStatus(await action())
      onUpdated()
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Unable to update this calendar feed.')
    } finally {
      pending.current = false
      setOperation(null)
    }
  }

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const form = event.currentTarget
    const fields = new FormData(form)
    void run(async () => {
      const feed = await addCalendarFeed(userId, String(fields.get('url')), String(fields.get('title')), String(fields.get('category')))
      onAdded(feed)
      form.reset()
      return `Added ${feed.title} and imported its events.`
    })
  }

  const sync = (feed: CalendarFeed) => {
    void run(async () => {
      const events = await syncCalendarFeed(userId, feed.id)
      return `Synced ${feed.title}. ${events.length} ${events.length === 1 ? 'event' : 'events'} in the feed.`
    }, feed.id)
  }

  return <div className="modal-backdrop" onClick={() => { if (!pending.current) onClose() }}>
    <section ref={dialog} tabIndex={-1} className="event-modal import-modal" role="dialog" aria-modal="true" aria-labelledby="import-title"
      onClick={event => event.stopPropagation()} onKeyDown={event => {
        if (event.key === 'Escape' && !pending.current) onClose()
        if (event.key !== 'Tab') return
        const controls = Array.from(dialog.current!.querySelectorAll<HTMLElement>('button:not(:disabled), input:not(:disabled), select:not(:disabled)'))
        if (!controls.length) { event.preventDefault(); dialog.current?.focus(); return }
        const first = controls[0]; const last = controls[controls.length - 1]
        if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last?.focus() }
        else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first?.focus() }
      }}>
      <button className="close-modal" type="button" disabled={!!operation} aria-label="Close calendar feeds" onClick={onClose}>×</button>
      <h2 id="import-title">Calendar feeds</h2>
      <p className="import-intro" id="import-description">Add an iCalendar (.ics) link to import its events. Sync a saved feed to replace its imported events with the latest version.</p>
      {feeds.length > 0 && <ul className="calendar-feed-list" aria-label="Saved calendar feeds">
        {feeds.map(feed => <li key={feed.id}>
          <span>{feed.title}</span>
          <button className="calendar-button" type="button" disabled={busy} aria-label={`Sync ${feed.title}`} onClick={() => sync(feed)}>
            {operation?.feedId === feed.id ? 'Syncing…' : 'Sync'}
          </button>
        </li>)}
      </ul>}
      {error && <div ref={errorFeedback} tabIndex={-1} className="event-error calendar-feed-feedback" role="alert">{error}</div>}
      <p className="event-disclaimer calendar-feed-feedback" role="status">{operation ? 'Fetching calendar events…' : status}</p>
      <form onSubmit={submit} aria-busy={!!operation && !operation.feedId} aria-describedby="import-description">
        <fieldset className="event-fields" disabled={busy}>
          <label>Calendar name<input className="field" name="title" required maxLength={255}/></label>
          <label>Calendar URL<input className="field" name="url" type="url" inputMode="url" required placeholder="https://example.com/calendar.ics" autoComplete="off" spellCheck={false}/></label>
          <label>Category<select name="category" defaultValue="PERSONAL">{categories.map(category => <option key={category} value={category.toUpperCase().replaceAll(' ', '_')}>{category}</option>)}</select></label>
          <button className="new-event-button" type="submit">{operation && !operation.feedId ? 'Adding…' : 'Add feed'}</button>
        </fieldset>
      </form>
    </section>
  </div>
}
