import { setSettings, useSettings } from '../state'
import { useEffect } from 'react'
import { ScrollArea, TopBar } from '../ui/controls'
import { MarkdownView } from '../ui/MarkdownView'
import help from '../help.md?raw'

export function HelpScreen() {
  const settings = useSettings()
  useEffect(() => {
    if (!settings.helpSeen) void setSettings({ helpSeen: true })
  }, [settings.helpSeen])
  return (
    <div className="screen">
      <TopBar back="/" title="도움말" />
      <ScrollArea id="help">
        <div className="content-width" style={{ padding: '8px 20px 60px', lineHeight: 1.7, fontSize: 15 }}>
          <MarkdownView markdown={help} />
        </div>
      </ScrollArea>
    </div>
  )
}
