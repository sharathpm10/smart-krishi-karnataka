/**
 * Phase 1 starter translations. In Phase 2 we move to react-i18next with
 * separate JSON files for every screen. Have a fluent Kannada reader review these.
 */
export type Language = 'en' | 'kn'

export const strings = {
  en: {
    appName: 'Smart Krishi – Karnataka',
    tagline: 'Transparent market prices and estimated net returns for Karnataka farmers',
    switchLanguage: 'ಕನ್ನಡ',
    systemStatus: 'System status',
    backend: 'Backend server',
    database: 'Database',
    mlService: 'AI / ML service',
    up: 'Running',
    down: 'Not available',
    optional: 'optional',
    lastChecked: 'Last checked',
    refresh: 'Refresh',
    districts: 'Karnataka districts',
    districtsNote: 'Loaded from MySQL through the Spring Boot API',
    search: 'Search district',
    noResults: 'No district found',
    loading: 'Loading…',
    backendError: 'Could not reach the backend server. Check that it is running on port 8080.',
    retry: 'Try again',
    starterNote: 'Phase 1 starter: this page only checks that all parts are connected. No market data is shown yet.',
  },
  kn: {
    appName: 'ಸ್ಮಾರ್ಟ್ ಕೃಷಿ – ಕರ್ನಾಟಕ',
    tagline: 'ಕರ್ನಾಟಕದ ರೈತರಿಗೆ ಪಾರದರ್ಶಕ ಮಾರುಕಟ್ಟೆ ಬೆಲೆ ಮತ್ತು ಅಂದಾಜು ನಿವ್ವಳ ಆದಾಯ',
    switchLanguage: 'English',
    systemStatus: 'ಸಿಸ್ಟಮ್ ಸ್ಥಿತಿ',
    backend: 'ಬ್ಯಾಕೆಂಡ್ ಸರ್ವರ್',
    database: 'ಡೇಟಾಬೇಸ್',
    mlService: 'ಎಐ / ಎಂಎಲ್ ಸೇವೆ',
    up: 'ಚಾಲನೆಯಲ್ಲಿದೆ',
    down: 'ಲಭ್ಯವಿಲ್ಲ',
    optional: 'ಐಚ್ಛಿಕ',
    lastChecked: 'ಕೊನೆಯ ಪರಿಶೀಲನೆ',
    refresh: 'ರಿಫ್ರೆಶ್ ಮಾಡಿ',
    districts: 'ಕರ್ನಾಟಕದ ಜಿಲ್ಲೆಗಳು',
    districtsNote: 'ಸ್ಪ್ರಿಂಗ್ ಬೂಟ್ API ಮೂಲಕ MySQL ನಿಂದ ಪಡೆಯಲಾಗಿದೆ',
    search: 'ಜಿಲ್ಲೆ ಹುಡುಕಿ',
    noResults: 'ಯಾವುದೇ ಜಿಲ್ಲೆ ಕಂಡುಬಂದಿಲ್ಲ',
    loading: 'ಲೋಡ್ ಆಗುತ್ತಿದೆ…',
    backendError: 'ಬ್ಯಾಕೆಂಡ್ ಸರ್ವರ್‌ಗೆ ಸಂಪರ್ಕಿಸಲು ಸಾಧ್ಯವಾಗಲಿಲ್ಲ. ಅದು ಪೋರ್ಟ್ 8080 ರಲ್ಲಿ ಚಾಲನೆಯಲ್ಲಿದೆಯೇ ಎಂದು ಪರಿಶೀಲಿಸಿ.',
    retry: 'ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ',
    starterNote: 'ಹಂತ 1 ಸ್ಟಾರ್ಟರ್: ಈ ಪುಟವು ಎಲ್ಲಾ ಭಾಗಗಳು ಸಂಪರ್ಕಗೊಂಡಿವೆಯೇ ಎಂದು ಮಾತ್ರ ಪರಿಶೀಲಿಸುತ್ತದೆ. ಇನ್ನೂ ಯಾವುದೇ ಮಾರುಕಟ್ಟೆ ದತ್ತಾಂಶ ತೋರಿಸಲಾಗುತ್ತಿಲ್ಲ.',
  },
} as const

export type Strings = { [K in keyof (typeof strings)['en']]: string }
