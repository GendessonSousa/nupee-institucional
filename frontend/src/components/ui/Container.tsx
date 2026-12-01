import type { ReactNode } from 'react';
import './ui.css';

interface ContainerProps {
  children: ReactNode;
  className?: string;
}

export function Container({ children, className }: ContainerProps) {
  const classes = className ? `nupee-container ${className}` : 'nupee-container';
  return <div className={classes}>{children}</div>;
}
