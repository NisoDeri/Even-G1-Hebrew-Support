import CoreModule from "core"
import {useState, useEffect, useCallback} from "react"
import {View, ScrollView, Platform, TouchableOpacity, TextInput, FlatList, Alert} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Icon} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"

interface QuickNote {
  id: string
  text: string
  timestamp: number
  source: string
}

function formatRelativeTime(timestamp: number): string {
  const now = Date.now()
  const diff = now - timestamp
  const seconds = Math.floor(diff / 1000)
  const minutes = Math.floor(seconds / 60)
  const hours = Math.floor(minutes / 60)
  const days = Math.floor(hours / 24)

  if (seconds < 60) return "just now"
  if (minutes < 60) return `${minutes}m ago`
  if (hours < 24) return `${hours}h ago`
  if (days < 7) return `${days}d ago`
  const date = new Date(timestamp)
  return date.toLocaleDateString()
}

export default function QuickNoteScreen() {
  const {goBack} = useNavigationHistory()
  const [notes, setNotes] = useState<QuickNote[]>([])
  const [noteText, setNoteText] = useState("")
  const [loading, setLoading] = useState(false)

  const loadNotes = useCallback(async () => {
    try {
      setLoading(true)
      const result = await CoreModule.getQuickNotes()
      setNotes(result as QuickNote[])
    } catch (error) {
      Toast.show({type: "error", text1: "Failed to load notes", text2: String(error)})
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadNotes()
  }, [loadNotes])

  const handleSave = useCallback(async () => {
    const trimmed = noteText.trim()
    if (!trimmed) return
    try {
      await CoreModule.addQuickNote(trimmed)
      setNoteText("")
      await loadNotes()
      Toast.show({type: "success", text1: "Note saved"})
    } catch (error) {
      Toast.show({type: "error", text1: "Failed to save note", text2: String(error)})
    }
  }, [noteText, loadNotes])

  const handleSaveAndSend = useCallback(async () => {
    const trimmed = noteText.trim()
    if (!trimmed) return
    try {
      await CoreModule.addQuickNote(trimmed)
      setNoteText("")
      await loadNotes()
      await CoreModule.displayNotesOnGlasses()
      Toast.show({type: "success", text1: "Note saved & sent to glasses"})
    } catch (error) {
      Toast.show({type: "error", text1: "Failed to save & send", text2: String(error)})
    }
  }, [noteText, loadNotes])

  const handleSendAllToGlasses = useCallback(async () => {
    try {
      await CoreModule.displayNotesOnGlasses()
      Toast.show({type: "success", text1: "Notes sent to glasses"})
    } catch (error) {
      Toast.show({type: "error", text1: "Failed to send notes", text2: String(error)})
    }
  }, [])

  const handleDeleteNote = useCallback(
    (note: QuickNote) => {
      Alert.alert("Delete Note", `Delete "${note.text.substring(0, 40)}${note.text.length > 40 ? "..." : ""}"?`, [
        {text: "Cancel", style: "cancel"},
        {
          text: "Delete",
          style: "destructive",
          onPress: async () => {
            try {
              // deleteQuickNote is not exposed via CoreModule yet, so we
              // clear all and re-add the remaining notes to stay in sync
              const remaining = notes.filter((n) => n.id !== note.id)
              await CoreModule.clearQuickNotes()
              for (const n of [...remaining].reverse()) {
                await CoreModule.addQuickNote(n.text)
              }
              await loadNotes()
              Toast.show({type: "success", text1: "Note deleted"})
            } catch (error) {
              Toast.show({type: "error", text1: "Failed to delete note", text2: String(error)})
            }
          },
        },
      ])
    },
    [notes, loadNotes],
  )

  const handleDeleteAll = useCallback(() => {
    if (notes.length === 0) return
    Alert.alert("Delete All Notes", `Delete all ${notes.length} notes? This cannot be undone.`, [
      {text: "Cancel", style: "cancel"},
      {
        text: "Delete All",
        style: "destructive",
        onPress: async () => {
          try {
            await CoreModule.clearQuickNotes()
            setNotes([])
            Toast.show({type: "success", text1: "All notes deleted"})
          } catch (error) {
            Toast.show({type: "error", text1: "Failed to delete notes", text2: String(error)})
          }
        },
      },
    ])
  }, [notes])

  const isNoteEmpty = noteText.trim().length === 0

  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Quick Notes" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: "#888", textAlign: "center"}}>
            This feature requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  const renderNoteItem = ({item}: {item: QuickNote}) => {
    const firstLine = item.text.split("\n")[0]
    const preview = firstLine.length > 60 ? firstLine.substring(0, 60) + "..." : firstLine
    const hasMoreLines = item.text.includes("\n") || firstLine.length < item.text.length

    return (
      <TouchableOpacity
        onLongPress={() => handleDeleteNote(item)}
        activeOpacity={0.7}
        style={{
          backgroundColor: "#2C2C2E",
          paddingVertical: 14,
          paddingHorizontal: 16,
          borderBottomWidth: 0.5,
          borderBottomColor: "#333",
        }}>
        <Text style={{color: "#E8E8E8", fontSize: 15, fontWeight: "400"}} numberOfLines={1}>
          {preview}
          {hasMoreLines ? " ..." : ""}
        </Text>
        <View style={{flexDirection: "row", justifyContent: "space-between", marginTop: 4}}>
          <Text style={{color: "#888", fontSize: 12}}>{formatRelativeTime(item.timestamp)}</Text>
          <Text style={{color: "#888", fontSize: 12}}>{item.source}</Text>
        </View>
      </TouchableOpacity>
    )
  }

  return (
    <Screen preset="fixed" className="px-0">
      <Header
        title="Quick Notes"
        subtitle={`${notes.length} note${notes.length !== 1 ? "s" : ""}`}
        leftIcon="chevron-left"
        onLeftPress={goBack}
      />

      <View style={{flex: 1, backgroundColor: "#1C1C1E"}}>
        {/* Input area */}
        <View style={{paddingHorizontal: 16, paddingTop: 12, paddingBottom: 8}}>
          <TextInput
            value={noteText}
            onChangeText={setNoteText}
            placeholder="Write a note..."
            placeholderTextColor="#555"
            multiline
            numberOfLines={4}
            textAlignVertical="top"
            style={{
              backgroundColor: "#2C2C2E",
              borderRadius: 12,
              padding: 14,
              fontSize: 15,
              color: "#E8E8E8",
              minHeight: 100,
              maxHeight: 160,
            }}
          />

          {/* Action buttons */}
          <View style={{flexDirection: "row", gap: 10, marginTop: 10}}>
            <TouchableOpacity
              onPress={handleSave}
              disabled={isNoteEmpty}
              style={{
                flex: 1,
                backgroundColor: isNoteEmpty ? "#333" : "#007AFF",
                borderRadius: 10,
                paddingVertical: 12,
                alignItems: "center",
              }}>
              <Text style={{color: isNoteEmpty ? "#666" : "#FFF", fontWeight: "600", fontSize: 15}}>Save</Text>
            </TouchableOpacity>

            <TouchableOpacity
              onPress={handleSaveAndSend}
              disabled={isNoteEmpty}
              style={{
                flex: 1,
                backgroundColor: isNoteEmpty ? "#333" : "#1C5A2E",
                borderRadius: 10,
                paddingVertical: 12,
                alignItems: "center",
              }}>
              <Text style={{color: isNoteEmpty ? "#666" : "#4ADE80", fontWeight: "600", fontSize: 15}}>
                Save & Send
              </Text>
            </TouchableOpacity>
          </View>
        </View>

        {/* Toolbar */}
        <View
          style={{
            flexDirection: "row",
            justifyContent: "space-between",
            paddingHorizontal: 16,
            paddingVertical: 10,
            borderBottomWidth: 0.5,
            borderBottomColor: "#333",
          }}>
          <TouchableOpacity
            onPress={handleSendAllToGlasses}
            disabled={notes.length === 0}
            style={{flexDirection: "row", alignItems: "center", gap: 6}}>
            <Icon name="glasses" size={16} color={notes.length === 0 ? "#555" : "#007AFF"} />
            <Text style={{color: notes.length === 0 ? "#555" : "#007AFF", fontSize: 13, fontWeight: "500"}}>
              Send All to Glasses
            </Text>
          </TouchableOpacity>

          <TouchableOpacity
            onPress={handleDeleteAll}
            disabled={notes.length === 0}
            style={{flexDirection: "row", alignItems: "center", gap: 6}}>
            <Icon name="trash" size={16} color={notes.length === 0 ? "#555" : "#FF453A"} />
            <Text style={{color: notes.length === 0 ? "#555" : "#FF453A", fontSize: 13, fontWeight: "500"}}>
              Delete All
            </Text>
          </TouchableOpacity>
        </View>

        {/* Notes list */}
        <FlatList
          data={notes}
          keyExtractor={(item) => item.id}
          renderItem={renderNoteItem}
          contentContainerStyle={{paddingBottom: 40}}
          onRefresh={loadNotes}
          refreshing={loading}
          ListEmptyComponent={
            <View style={{alignItems: "center", marginTop: 48, paddingHorizontal: 24}}>
              <Text style={{color: "#888", fontSize: 16, fontWeight: "500", marginBottom: 8}}>No notes yet</Text>
              <Text style={{color: "#666", fontSize: 13, textAlign: "center", lineHeight: 20}}>
                Type a note above and tap Save. Long-press a note to delete it.
              </Text>
            </View>
          }
        />
      </View>
    </Screen>
  )
}
