package com.example.connectionhelp

import com.example.server.ServerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionHelpPresentationTest {

    @Test
    fun entryShowsOnlyForOnlineSleepingAndProblemStates() {
        val shown = listOf(
            ServerStatus.ONLINE,
            ServerStatus.SLEEPING,
            ServerStatus.CRASHED,
            ServerStatus.FAILED,
            ServerStatus.WORLD_LOAD_FAILED,
            ServerStatus.PORT_MISMATCH,
            ServerStatus.PROTOCOL_MISMATCH,
        )
        shown.forEach { status ->
            assertTrue(status.name, ConnectionHelpPresentation.shouldShowEntry(status))
        }
        val hidden = listOf(
            ServerStatus.STOPPED,
            ServerStatus.PREPARING,
            ServerStatus.DOWNLOADING,
            ServerStatus.STARTING,
            ServerStatus.PROCESS_STARTED,
            ServerStatus.NETWORK_READY,
            ServerStatus.ENGINE_READY,
            ServerStatus.WORLD_PROVISIONALLY_LOADED,
            ServerStatus.WORLD_VERIFIED,
            ServerStatus.STOPPING,
        )
        hidden.forEach { status ->
            assertFalse(status.name, ConnectionHelpPresentation.shouldShowEntry(status))
        }
    }

    @Test
    fun addressStepSkippedForConsoleAndPlayingSymptoms() {
        assertFalse(ConnectionHelpPresentation.addressStepNeeded(ConnectionHelpClient.CONSOLE, ConnectionHelpSymptom.TIMEOUT))
        assertFalse(ConnectionHelpPresentation.addressStepNeeded(ConnectionHelpClient.JAVA, ConnectionHelpSymptom.LAGGY))
        assertFalse(ConnectionHelpPresentation.addressStepNeeded(ConnectionHelpClient.JAVA, ConnectionHelpSymptom.DISCONNECTS))
        assertTrue(ConnectionHelpPresentation.addressStepNeeded(ConnectionHelpClient.JAVA, ConnectionHelpSymptom.TIMEOUT))
        assertTrue(ConnectionHelpPresentation.addressStepNeeded(ConnectionHelpClient.BEDROCK, ConnectionHelpSymptom.NOT_LISTED))
    }

    @Test
    fun questionTotalAndStepInfoClampToTotal() {
        assertEquals(
            4,
            ConnectionHelpPresentation.totalQuestions(ConnectionHelpClient.JAVA, ConnectionHelpSymptom.TIMEOUT),
        )
        assertEquals(
            3,
            ConnectionHelpPresentation.totalQuestions(ConnectionHelpClient.CONSOLE, ConnectionHelpSymptom.TIMEOUT),
        )
        assertEquals(
            3,
            ConnectionHelpPresentation.totalQuestions(ConnectionHelpClient.JAVA, ConnectionHelpSymptom.LAGGY),
        )

        val javaAnswers = ConnectionHelpAnswers(
            client = ConnectionHelpClient.JAVA,
            symptom = ConnectionHelpSymptom.TIMEOUT,
        )
        assertEquals(
            ConnectionHelpStepInfo(1, 4),
            ConnectionHelpPresentation.stepInfo(ConnectionHelpPage.CLIENT, javaAnswers),
        )
        assertEquals(
            ConnectionHelpStepInfo(2, 4),
            ConnectionHelpPresentation.stepInfo(ConnectionHelpPage.LOCATION, javaAnswers),
        )
        assertEquals(
            ConnectionHelpStepInfo(3, 4),
            ConnectionHelpPresentation.stepInfo(ConnectionHelpPage.SYMPTOM, javaAnswers),
        )
        assertEquals(
            ConnectionHelpStepInfo(4, 4),
            ConnectionHelpPresentation.stepInfo(ConnectionHelpPage.ADDRESS, javaAnswers),
        )
        assertEquals(
            ConnectionHelpStepInfo(4, 4),
            ConnectionHelpPresentation.stepInfo(ConnectionHelpPage.RESULT, javaAnswers),
        )

        val consoleAnswers = ConnectionHelpAnswers(
            client = ConnectionHelpClient.CONSOLE,
            symptom = ConnectionHelpSymptom.TIMEOUT,
        )
        assertEquals(
            ConnectionHelpStepInfo(3, 3),
            ConnectionHelpPresentation.stepInfo(ConnectionHelpPage.RESULT, consoleAnswers),
        )
        assertEquals(
            ConnectionHelpStepInfo(3, 3),
            ConnectionHelpPresentation.stepInfo(ConnectionHelpPage.STUCK, consoleAnswers),
        )
    }

    @Test
    fun symptomsAreGroupedConsistently() {
        val all = ConnectionHelpSymptom.values().toList()
        val grouped = SymptomGroup.values().flatMap { ConnectionHelpPresentation.symptomsFor(it) }
        assertEquals(all.toSet(), grouped.toSet())
        SymptomGroup.values().forEach { group ->
            assertTrue(ConnectionHelpPresentation.symptomsFor(group).isNotEmpty())
            assertTrue(ConnectionHelpPresentation.symptomsFor(group).all { it.group == group })
        }
    }

    @Test
    fun correctJavaAddressIsRecognizedWithDefaultAndExplicitPort() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 25565,
        )
        val implicitPort = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.THIS_PHONE,
                typedAddress = "192.168.1.50",
            ),
        )
        assertNotNull(implicitPort)
        assertEquals(AddressOutcome.CORRECT, implicitPort!!.outcome)
        assertTrue(implicitPort.addressOk)
        assertEquals("192.168.1.50:25565", implicitPort.correctAddress)

        val explicitPort = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.SAME_WIFI,
                typedAddress = "192.168.1.50:25565",
            ),
        )
        assertNotNull(explicitPort)
        assertEquals(AddressOutcome.CORRECT, explicitPort!!.outcome)
        assertTrue(explicitPort.addressOk)
    }

    @Test
    fun correctBedrockAddressUsesBlankPortDefault() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = false,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 19132,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                typedAddress = "192.168.1.50",
                typedPort = "",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.CORRECT, result!!.outcome)
        assertEquals("192.168.1.50", result.correctAddress)
    }

    @Test
    fun javaWrongPortReportsCorrectPortAndOffersCopy() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 25565,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.THIS_PHONE,
                typedAddress = "192.168.1.50:25566",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.WRONG_PORT, result!!.outcome)
        val finding = result.finding
        assertNotNull(finding)
        assertEquals("The port is wrong", finding!!.title)
        assertTrue(finding.issue.contains("25566"))
        assertTrue(finding.issue.contains("25565"))
        assertEquals(FindingAction.COPY_ADDRESS, finding.action)
        assertEquals("192.168.1.50:25565", finding.copyText)
    }

    @Test
    fun localhostOnThisPhoneMatchesWhenPortMatches() {
        val javaFacts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 25565,
        )
        val javaResult = ConnectionHelpPresentation.checkAddress(
            javaFacts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.THIS_PHONE,
                typedAddress = "localhost",
            ),
        )
        assertNotNull(javaResult)
        assertEquals(AddressOutcome.CORRECT, javaResult!!.outcome)
        assertEquals("localhost:25565", javaResult.correctAddress)

        val bedrockFacts = ConnectionHelpFacts(
            isJavaEdition = false,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 19132,
        )
        val bedrockResult = ConnectionHelpPresentation.checkAddress(
            bedrockFacts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.THIS_PHONE,
                typedAddress = "localhost",
                typedPort = "19132",
            ),
        )
        assertNotNull(bedrockResult)
        assertEquals(AddressOutcome.CORRECT, bedrockResult!!.outcome)
        assertEquals("localhost", bedrockResult.correctAddress)
    }

    @Test
    fun localhostOnThisPhoneWithWrongPortReportsWrongPort() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 25565,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.THIS_PHONE,
                typedAddress = "localhost:25566",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.WRONG_PORT, result!!.outcome)
    }

    @Test
    fun localhostElsewhereExplainsDeviceScope() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 25565,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.SAME_WIFI,
                typedAddress = "localhost",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.LOCALHOST, result!!.outcome)
        val finding = result.finding
        assertNotNull(finding)
        assertTrue(finding!!.title.contains("localhost"))
        assertEquals(FindingAction.COPY_ADDRESS, finding.action)
        assertEquals("192.168.1.50:25565", finding.copyText)
        assertEquals("Copy correct address", finding.actionLabel)
    }

    @Test
    fun privateAddressFromElsewhereIsWifiOnly() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 25565,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.ELSEWHERE,
                typedAddress = "10.0.0.5",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.WIFI_ONLY, result!!.outcome)
        val finding = result.finding
        assertNotNull(finding)
        assertTrue(finding!!.title.contains("Wi-Fi"))
        assertEquals(FindingAction.OPEN_NETWORK_ACCESS, finding.action)
    }

    @Test
    fun differentPrivateAddressOnSameWifiIsWrongLan() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 25565,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.SAME_WIFI,
                typedAddress = "192.168.1.51",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.WRONG_LAN, result!!.outcome)
        val finding = result.finding
        assertNotNull(finding)
        assertEquals("That isn't this phone's address", finding!!.title)
        assertEquals(FindingAction.COPY_ADDRESS, finding.action)
        assertEquals("192.168.1.50:25565", finding.copyText)
    }

    @Test
    fun closeMisspellingIsFlaggedAsTypo() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "play.example.com",
            port = 25565,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.SAME_WIFI,
                typedAddress = "play.exampel.com",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.TYPO, result!!.outcome)
        val finding = result.finding
        assertNotNull(finding)
        assertTrue(finding!!.title.contains("typo"))
        assertEquals(FindingAction.COPY_ADDRESS, finding.action)
        assertEquals("play.example.com:25565", finding.copyText)
    }

    @Test
    fun bedrockPortInAddressFieldIsRejectedWithCopy() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = false,
            serverStatus = ServerStatus.ONLINE,
            address = "192.168.1.50",
            port = 19132,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                typedAddress = "192.168.1.50:19132",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.PORT_IN_ADDRESS, result!!.outcome)
        val finding = result.finding
        assertNotNull(finding)
        assertTrue(finding!!.fix.contains("19132"))
        assertEquals(FindingAction.COPY_ADDRESS, finding.action)
        assertEquals("192.168.1.50", finding.copyText)
        assertEquals("Copy server address", finding.actionLabel)
    }

    @Test
    fun unrelatedAddressIsUnknownWhenServerAddressIsKnown() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "play.example.com",
            port = 25565,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.SAME_WIFI,
                typedAddress = "other.example.org",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.UNKNOWN, result!!.outcome)
        val finding = result.finding
        assertNotNull(finding)
        assertEquals("That isn't this server's address", finding!!.title)
        assertEquals(FindingAction.COPY_ADDRESS, finding.action)
    }

    @Test
    fun checkAddressReturnsNullWhenTypedAddressEmptyOrServerAddressUnknown() {
        val unknownFacts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "0.0.0.0",
            port = 25565,
        )
        assertNull(
            ConnectionHelpPresentation.checkAddress(
                unknownFacts,
                ConnectionHelpAnswers(
                    client = ConnectionHelpClient.JAVA,
                    location = ConnectionHelpLocation.SAME_WIFI,
                    typedAddress = "192.168.1.50",
                ),
            ),
        )
        assertNull(
            ConnectionHelpPresentation.checkAddress(
                unknownFacts.copy(address = null),
                ConnectionHelpAnswers(
                    client = ConnectionHelpClient.JAVA,
                    location = ConnectionHelpLocation.SAME_WIFI,
                    typedAddress = "192.168.1.50",
                ),
            ),
        )
        assertNull(
            ConnectionHelpPresentation.checkAddress(
                unknownFacts,
                ConnectionHelpAnswers(
                    client = ConnectionHelpClient.JAVA,
                    location = ConnectionHelpLocation.SAME_WIFI,
                    typedAddress = "   ",
                ),
            ),
        )
    }

    @Test
    fun localhostOnThisPhoneStillMatchesWhenAddressFactUnknown() {
        val facts = ConnectionHelpFacts(
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = null,
            port = 25565,
        )
        val result = ConnectionHelpPresentation.checkAddress(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.THIS_PHONE,
                typedAddress = "localhost",
            ),
        )
        assertNotNull(result)
        assertEquals(AddressOutcome.CORRECT, result!!.outcome)
        assertEquals("localhost:25565", result.correctAddress)
    }

    @Test
    fun sleepingAndStoppedStatusesProduceWakeAndStartActions() {
        val sleeping = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(serverName = "s", isJavaEdition = true, serverStatus = ServerStatus.SLEEPING),
            ConnectionHelpAnswers(),
        )
        assertEquals(ConnectionHelpPresentation.RESULT_TITLE_ONE, sleeping.title)
        assertEquals(ConnectionHelpPresentation.RESULT_SUBTITLE, sleeping.subtitle)
        assertEquals(1, sleeping.causeCount)
        assertEquals(FindingAction.WAKE_SERVER, sleeping.findings.single().action)
        assertFalse(sleeping.showAddressOk)

        val stopped = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(serverName = "s", isJavaEdition = true, serverStatus = ServerStatus.STOPPED),
            ConnectionHelpAnswers(),
        )
        assertEquals(1, stopped.causeCount)
        assertEquals(FindingAction.START_SERVER, stopped.findings.single().action)
    }

    @Test
    fun problemStatusOpensConsoleAndStartingStatusHasNoAction() {
        val crashed = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(serverName = "s", isJavaEdition = true, serverStatus = ServerStatus.CRASHED),
            ConnectionHelpAnswers(),
        )
        assertEquals(1, crashed.causeCount)
        assertEquals(FindingAction.OPEN_CONSOLE, crashed.findings.single().action)
        assertTrue(crashed.findings.single().issue.contains("Crashed"))

        val starting = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(serverName = "s", isJavaEdition = true, serverStatus = ServerStatus.STARTING),
            ConnectionHelpAnswers(),
        )
        assertEquals("The server is still starting", starting.findings.single().title)
        assertNull(starting.findings.single().action)
    }

    @Test
    fun javaClientOnBedrockServerIsRedirectedToSettings() {
        val result = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(isJavaEdition = false, serverStatus = ServerStatus.ONLINE),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.SAME_WIFI,
                addressSkipped = true,
            ),
        )
        assertEquals(1, result.causeCount)
        assertEquals("Java can't join this server", result.findings.single().title)
        assertEquals(FindingAction.OPEN_SETTINGS, result.findings.single().action)
    }

    @Test
    fun bedrockOnJavaRequiresGeyserAndFallsBackWhenEnabled() {
        val blocked = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = false,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                addressSkipped = true,
            ),
        )
        assertEquals(1, blocked.causeCount)
        assertEquals("Bedrock can't join yet", blocked.findings.single().title)
        assertEquals(FindingAction.OPEN_SETTINGS, blocked.findings.single().action)

        val allowed = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                addressSkipped = true,
            ),
        )
        assertEquals(0, allowed.causeCount)
        assertEquals(ConnectionHelpPresentation.RESULT_TITLE_NONE, allowed.title)
        assertEquals(ConnectionHelpPresentation.RESULT_SUBTITLE_NONE, allowed.subtitle)
        assertEquals(FindingAction.OPEN_CONSOLE, allowed.findings.single().action)
    }

    @Test
    fun versionMismatchUsesRealServerVersion() {
        val result = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
                minecraftVersion = "1.21.4",
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.OUTDATED,
                addressSkipped = true,
            ),
        )
        assertEquals(1, result.causeCount)
        val finding = result.findings.single()
        assertEquals("Their version doesn't match", finding.title)
        assertTrue(finding.issue.contains("1.21.4"))
        assertTrue(finding.fix.contains("1.21.4"))
    }

    @Test
    fun whitelistFindingOnlyAppearsWhenWhitelistIsOn() {
        val on = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
                whitelistEnabled = true,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.WHITELIST,
                addressSkipped = true,
            ),
        )
        assertEquals(1, on.causeCount)
        assertEquals("The whitelist is on", on.findings.single().title)
        assertEquals(FindingAction.OPEN_SETTINGS, on.findings.single().action)

        val off = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
                whitelistEnabled = false,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.WHITELIST,
                addressSkipped = true,
            ),
        )
        assertEquals(0, off.causeCount)
        assertEquals(ConnectionHelpPresentation.RESULT_TITLE_NONE, off.title)
    }

    @Test
    fun fullServerUsesRealCountsOtherwisePointsToBanList() {
        val full = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
                currentPlayers = 20,
                maxPlayers = 20,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.BANNED_FULL,
                addressSkipped = true,
            ),
        )
        assertEquals(1, full.causeCount)
        assertEquals("The server is full", full.findings.single().title)
        assertTrue(full.findings.single().issue.contains("20 of 20"))
        assertEquals(FindingAction.OPEN_SETTINGS, full.findings.single().action)

        val notFull = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
                currentPlayers = 5,
                maxPlayers = 20,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.BANNED_FULL,
                addressSkipped = true,
            ),
        )
        assertEquals(1, notFull.causeCount)
        assertEquals("They may be banned", notFull.findings.single().title)
        assertEquals(FindingAction.OPEN_OVERVIEW, notFull.findings.single().action)
    }

    @Test
    fun sessionFindingOnlyAppearsWhenOnlineModeIsOn() {
        val on = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
                onlineMode = true,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.SESSION,
                addressSkipped = true,
            ),
        )
        assertEquals(1, on.causeCount)
        assertEquals("Their login wasn't accepted", on.findings.single().title)
        assertEquals(FindingAction.OPEN_SETTINGS, on.findings.single().action)

        val off = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
                onlineMode = false,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.SESSION,
                addressSkipped = true,
            ),
        )
        assertEquals(0, off.causeCount)
        assertEquals(ConnectionHelpPresentation.RESULT_TITLE_NONE, off.title)
    }

    @Test
    fun matchingAddressSubtitleTakesPriorityAndRouterGuidanceIsAdded() {
        val facts = ConnectionHelpFacts(
            serverName = "s",
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "play.example.com",
            port = 25565,
        )
        val result = ConnectionHelpPresentation.buildResult(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.ELSEWHERE,
                symptom = ConnectionHelpSymptom.TIMEOUT,
                typedAddress = "play.example.com",
            ),
        )
        assertTrue(result.showAddressOk)
        assertEquals(ConnectionHelpPresentation.RESULT_SUBTITLE_ADDRESS_OK, result.subtitle)
        assertEquals(1, result.causeCount)
        val finding = result.findings.single()
        assertEquals("Check your router connection", finding.title)
        assertEquals(FindingAction.OPEN_NETWORK_ACCESS, finding.action)
        assertNotNull(result.addressFinding)
        assertEquals(AddressOutcome.CORRECT, result.addressFinding!!.outcome)
    }

    @Test
    fun multipleCausesUseTwoCauseTitle() {
        val result = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = false,
                whitelistEnabled = true,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.WHITELIST,
                addressSkipped = true,
            ),
        )
        assertEquals(2, result.causeCount)
        assertEquals(ConnectionHelpPresentation.RESULT_TITLE_TWO, result.title)
        assertEquals(ConnectionHelpPresentation.RESULT_SUBTITLE, result.subtitle)
    }

    @Test
    fun consoleClientGetsRelayGuidanceWithoutCopyAction() {
        val result = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = false,
                serverStatus = ServerStatus.ONLINE,
                address = "192.168.1.50",
                port = 19132,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.CONSOLE,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.TIMEOUT,
            ),
        )
        assertEquals(1, result.causeCount)
        val finding = result.findings.single()
        assertEquals("Consoles can't type an address", finding.title)
        assertNull(finding.action)
        assertTrue(finding.fix.contains("BedrockTogether"))
    }

    @Test
    fun sameWifiNotListedMentionsWifiIsolationAndIosPermission() {
        val result = ConnectionHelpPresentation.buildResult(
            ConnectionHelpFacts(
                isJavaEdition = true,
                serverStatus = ServerStatus.ONLINE,
                geyserEnabled = true,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.NOT_LISTED,
                addressSkipped = true,
            ),
        )
        assertEquals(1, result.causeCount)
        val finding = result.findings.single()
        assertTrue(finding.title.contains("Wi-Fi"))
        assertTrue(finding.issue.contains("Local Network"))
    }

    @Test
    fun stuckSummaryContainsRealFactsAndSkipsUnknownAddress() {
        val facts = ConnectionHelpFacts(
            serverName = "My Server",
            isJavaEdition = true,
            serverStatus = ServerStatus.ONLINE,
            address = "play.example.com",
            port = 25565,
            minecraftVersion = "1.21.4",
        )
        val summary = ConnectionHelpPresentation.buildStuckSummary(
            facts,
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.JAVA,
                location = ConnectionHelpLocation.SAME_WIFI,
                symptom = ConnectionHelpSymptom.TIMEOUT,
                typedAddress = "play.example.com",
                typedPort = "",
            ),
        )
        val lines = summary.lines()
        assertTrue(lines.contains("Server: My Server"))
        assertTrue(lines.contains("Edition: Java Edition"))
        assertTrue(lines.contains("Status: Online"))
        assertTrue(lines.contains("Address: play.example.com:25565"))
        assertTrue(lines.contains("Server version: 1.21.4"))
        assertTrue(lines.contains("Minecraft: Java Edition"))
        assertTrue(lines.contains("Location: On this Wi-Fi"))
        assertTrue(lines.contains("Symptom: It can't connect"))
        assertTrue(lines.contains("Typed address: play.example.com"))

        val unknownSummary = ConnectionHelpPresentation.buildStuckSummary(
            ConnectionHelpFacts(
                serverName = "",
                isJavaEdition = false,
                serverStatus = ServerStatus.STOPPED,
                address = "Unavailable",
                port = 19132,
            ),
            ConnectionHelpAnswers(
                client = ConnectionHelpClient.BEDROCK,
                location = ConnectionHelpLocation.THIS_PHONE,
                symptom = ConnectionHelpSymptom.OTHER,
                typedAddress = "192.168.1.50",
                typedPort = "19132",
                addressSkipped = true,
            ),
        )
        val unknownLines = unknownSummary.lines()
        assertTrue(unknownLines.contains("Server: (unnamed)"))
        assertTrue(unknownLines.contains("Edition: Bedrock Edition"))
        assertTrue(unknownLines.contains("Status: Offline"))
        assertTrue(unknownLines.contains("Address: not known"))
        assertTrue(unknownLines.contains("Address check: skipped"))
        assertFalse(unknownSummary.contains("Server version:"))
    }
}