import {View} from "react-native"

import {Screen, Header, Text} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"

export default function MiniApp() {
  const {goBack} = useNavigationHistory()

  return (
    <Screen preset="fixed" safeAreaEdges={[]}>
      <Header
        title="MiniApp"
        titleMode="center"
        leftIcon="chevron-left"
        onLeftPress={() => goBack()}
        style={{height: 44}}
      />
      <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
        <Text style={{color: "#888", fontSize: 16, textAlign: "center"}}>
          Test MiniApp environment.{"\n\n"}
          Local MiniApps require HTML bundles to be installed.
        </Text>
      </View>
    </Screen>
  )
}
