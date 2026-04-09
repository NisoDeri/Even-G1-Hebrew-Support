import {Header, Screen, Text} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {View} from "react-native"

export default function LayoutSettingsScreen() {
  const {goBack} = useNavigationHistory()

  return (
    <Screen preset="fixed">
      <Header title="Layout Settings" leftIcon="chevron-left" onLeftPress={() => goBack()} />

      <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
        <Text style={{fontSize: 16, color: "#888", textAlign: "center", lineHeight: 24}}>
          Layout customization coming soon.{"\n\n"}
          Home screen tiles will be customizable in a future update.
        </Text>
      </View>
    </Screen>
  )
}
