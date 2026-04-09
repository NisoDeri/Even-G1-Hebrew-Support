import {ActivityIndicator, View, ViewStyle} from "react-native"
import {useLocalSearchParams} from "expo-router"

import {Screen, Text} from "@/components/ignite"
import {useAppTheme} from "@/contexts/ThemeContext"
import {ThemedStyle} from "@/theme"

export default function LoadingScreen() {
  const {themed} = useAppTheme()
  const {packageName} = useLocalSearchParams<{packageName: string}>()

  return (
    <Screen preset="fixed" contentContainerStyle={themed($container)}>
      <View style={themed($mainContainer)}>
        <View style={themed($infoContainer)}>
          <ActivityIndicator size="large" color="#007AFF" />
          <Text style={{color: "#888", fontSize: 14, marginTop: 16}}>
            Loading {packageName || "package"}...
          </Text>
        </View>
      </View>
    </Screen>
  )
}

const $container: ThemedStyle<ViewStyle> = () => ({
  flex: 1,
})

const $mainContainer: ThemedStyle<ViewStyle> = ({spacing}) => ({
  flex: 1,
  flexDirection: "column",
  justifyContent: "space-between",
  padding: spacing.s6,
})

const $infoContainer: ThemedStyle<ViewStyle> = ({spacing}) => ({
  flex: 1,
  justifyContent: "center",
  alignItems: "center",
  paddingTop: spacing.s8,
})
