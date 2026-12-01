import type { AnchorHTMLAttributes, ButtonHTMLAttributes, ReactNode } from 'react';
import './ui.css';

type ButtonVariant = 'primary' | 'secondary' | 'outline' | 'outline-light' | 'ghost';
type ButtonSize = 'sm' | 'md' | 'lg';

interface BaseProps {
  children: ReactNode;
  variant?: ButtonVariant;
  size?: ButtonSize;
  className?: string;
}

type ButtonProps = BaseProps & ButtonHTMLAttributes<HTMLButtonElement>;
type LinkButtonProps = BaseProps & AnchorHTMLAttributes<HTMLAnchorElement>;

function buildButtonClasses(variant: ButtonVariant, size: ButtonSize, className?: string) {
  const base = `nupee-btn nupee-btn--${variant} nupee-btn--${size}`;
  return className ? `${base} ${className}` : base;
}

export function Button({
  children,
  variant = 'primary',
  size = 'md',
  type = 'button',
  className,
  ...rest
}: ButtonProps) {
  return (
    <button type={type} className={buildButtonClasses(variant, size, className)} {...rest}>
      {children}
    </button>
  );
}

export function LinkButton({
  children,
  variant = 'primary',
  size = 'md',
  className,
  ...rest
}: LinkButtonProps) {
  return (
    <a className={buildButtonClasses(variant, size, className)} {...rest}>
      {children}
    </a>
  );
}
