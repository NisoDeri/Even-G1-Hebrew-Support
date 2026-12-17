import {create} from "zustand"

interface DisplayStore {
  currentEvent: any
  dashboardEvent: any
  mainEvent: any
  nativeBmpActive: boolean
  setDisplayEvent: (eventString: string) => void
  setNativeBmpEvent: (eventString: string) => void
  clearNativeBmp: () => void
  /** The glasses were cleared (0x18): show an empty mirror. */
  clearMirror: () => void
  view: string
  setView: (view: string) => void
}

export const useDisplayStore = create<DisplayStore>((set, get) => ({
  currentEvent: {} as any,
  dashboardEvent: {} as any,
  mainEvent: {} as any,
  nativeBmpActive: false,
  view: "dashboard",
  setDisplayEvent: (eventString: string) => {
    const event = JSON.parse(eventString)
    const currentView = get().view

    // When native BMP is active, block ALL cloud text events from overwriting the mirror
    if (get().nativeBmpActive && event.layout?.layoutType !== "bitmap_view") {
      return
    }

    const updates: any = {
      [event.view === "dashboard" ? "dashboardEvent" : "mainEvent"]: event,
    }

    if (event.view === currentView) {
      updates.currentEvent = event
    }

    set(updates)
  },
  setNativeBmpEvent: (eventString: string) => {
    const event = JSON.parse(eventString)
    const viewKey = event.view === "dashboard" ? "dashboardEvent" : "mainEvent"
    set({
      currentEvent: event,
      [viewKey]: event,
      nativeBmpActive: true,
    })
  },
  clearNativeBmp: () => {
    set({nativeBmpActive: false})
  },
  clearMirror: () => {
    set({currentEvent: {}, mainEvent: {}, nativeBmpActive: false})
  },
  setView: (view: string) => {
    const currentView = get().view
    if (view === currentView) {
      return
    }

    let newEvent
    if (view === "dashboard") {
      newEvent = get().dashboardEvent
    } else {
      newEvent = get().mainEvent
    }
    set({view, currentEvent: newEvent})
  },
}))
