interface EndodonticMotifProps {
  className?: string;
}

/**
 * Grafismo técnico decorativo inspirado em anatomia radicular e retículo de microscopia.
 * Não representa logotipo oficial.
 */
export function EndodonticMotif({ className }: EndodonticMotifProps) {
  return (
    <svg
      className={className}
      viewBox="0 0 220 260"
      fill="none"
      aria-hidden="true"
    >
      {/* Retículo / escala micrométrica de microscopia */}
      <circle cx="110" cy="110" r="88" stroke="currentColor" strokeWidth="1" strokeDasharray="3 5" opacity="0.45" />
      <circle cx="110" cy="110" r="54" stroke="currentColor" strokeWidth="1" opacity="0.35" />
      <path d="M12 110H46M174 110H208M110 12V46M110 174V208" stroke="currentColor" strokeWidth="1" opacity="0.4" />
      {/* Contorno estilizado de anatomia dental e sistema de canais radiculares */}
      <path
        d="M78 62C78 46 92 38 110 38C128 38 142 46 142 62C142 78 134 90 132 108C129 138 136 184 126 220C123 230 117 232 114 220C110 198 112 162 110 144C108 162 110 198 106 220C103 232 97 230 94 220C84 184 91 138 88 108C86 90 78 78 78 62Z"
        stroke="currentColor"
        strokeWidth="1.5"
        opacity="0.72"
      />
      {/* Eixo de canal radicular */}
      <path
        d="M104 68C105 92 101 132 98 214M116 68C115 92 119 132 122 214"
        stroke="currentColor"
        strokeWidth="1.15"
        strokeDasharray="2 3"
        opacity="0.85"
      />
    </svg>
  );
}
