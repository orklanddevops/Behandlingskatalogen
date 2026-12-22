'use client'

import { Dispatch, ReactNode, SetStateAction, createContext, useState } from 'react'

export const GuidePreferences = createContext<{
  preview: string
  setPreview: Dispatch<SetStateAction<string>>
}>({
  preview: 'OWN',
  setPreview: () => undefined,
})

export function GuidePreferencesProvider({ children }: { children: ReactNode }) {
  const [preview, setPreview] = useState('OWN')
  return (
    <GuidePreferences.Provider value={{ preview, setPreview }}>
      {children}
    </GuidePreferences.Provider>
  )
}
