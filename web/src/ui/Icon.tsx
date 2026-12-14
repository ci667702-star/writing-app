import { ICONS, type IconName } from './iconPaths'

export function Icon({ name, size = 24, className }: { name: IconName; size?: number; className?: string }) {
  const icon = ICONS[name]
  return (
    <svg
      className={`icon${className ? ' ' + className : ''}`}
      width={size}
      height={size}
      viewBox="0 0 24 24"
      aria-hidden="true"
      style={icon.mirror ? { transform: 'scaleX(var(--mirror, 1))' } : undefined}
    >
      {icon.paths.map((d, i) =>
        d.startsWith('!') ? <path key={i} d={d.slice(1)} fillRule="evenodd" /> : <path key={i} d={d} />,
      )}
    </svg>
  )
}

export function IconButton({
  icon,
  label,
  onClick,
  disabled,
  size = 24,
  small,
  className,
}: {
  icon: IconName
  label: string
  onClick?: (e: React.MouseEvent<HTMLButtonElement>) => void
  disabled?: boolean
  size?: number
  small?: boolean
  className?: string
}) {
  return (
    <button
      type="button"
      className={`icon-btn${small ? ' small' : ''}${className ? ' ' + className : ''}`}
      aria-label={label}
      title={label}
      onClick={onClick}
      disabled={disabled}
    >
      <Icon name={icon} size={size} />
    </button>
  )
}
