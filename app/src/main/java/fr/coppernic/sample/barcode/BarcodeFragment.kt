package fr.coppernic.sample.barcode

import android.Manifest
import android.R.attr.data
import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.preference.PreferenceManager
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CompoundButton
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import fr.coppernic.sample.barcode.databinding.DialogBinding
import fr.coppernic.sample.barcode.databinding.FragmentBarcodeBinding
import fr.coppernic.sample.barcode.preferences.SettingsActivity
import fr.coppernic.sdk.barcode.BarcodeReader
import fr.coppernic.sdk.barcode.Symbol
import fr.coppernic.sdk.barcode.SymbolSetting
import fr.coppernic.sdk.barcode.SymbolSetting.SettingParam
import fr.coppernic.sdk.barcode.core.Parameter.ParamType
import fr.coppernic.sdk.power.PowerManager
import fr.coppernic.sdk.power.api.PowerListener
import fr.coppernic.sdk.power.api.peripheral.Peripheral
import fr.coppernic.sdk.utils.core.CpcBytes
import fr.coppernic.sdk.utils.core.CpcResult.RESULT
import fr.coppernic.sdk.utils.io.InstanceListener
import java.util.Locale


/**
 * A placeholder fragment containing a simple view.
 */
class BarcodeFragment : Fragment() {
    private val handler = Handler()

    private var _binding: FragmentBarcodeBinding? = null
    private val binding get() = _binding!!


//    @BindView(R.id.btnOpen)
//    var btnOpen: Button? = null
//
//    @BindView(R.id.btnFirm)
//    var btnFirm: Button? = null
//
//    @BindView(R.id.btnScan)
//    var btnScan: Button? = null
//
//    @BindView(R.id.btnGetParam)
//    var btnGetParam: Button? = null
//
//    @BindView(R.id.btnSetParam)
//    var btnSetParam: Button? = null
//
//    @BindView(R.id.btnGetSym)
//    var btnGetSym: Button? = null
//
//    @BindView(R.id.btnSetSym)
//    var btnSetSym: Button? = null
//
//    @BindView(R.id.txtSetParam)
//    var edtSetParam: EditText? = null
//
//    @BindView(R.id.spinnerSetParam)
//    var spinnerSetParam: Spinner? = null
//
//    @BindView(R.id.spinnerGetParam)
//    var spinnerGetParam: Spinner? = null
//
//    @BindView(R.id.spinnerGetSym)
//    var spinnerGetSym: Spinner? = null
//
//    @BindView(R.id.spinnerSetSym)
//    var spinnerSetSym: Spinner? = null
//
//    @BindView(R.id.checkGetParam)
//    var checkGetParam: CheckBox? = null
//
//    @BindView(R.id.txtLog)
//    var txtLog: TextView? = null
//
//    @BindView(R.id.checkGetSym)
//    var checkGetSym: CheckBox? = null
//
//    @BindView(R.id.checkReloadAll)
//    var checkGetAllSym: CheckBox? = null
//
//    @Nullable
//    @BindView(R.id.switchSymEnable)
//    var dialogSwitch: Switch? = null
//
//    @Nullable
//    @BindView(R.id.edtPrefix)
//    var dialogPrefix: EditText? = null
//
//    @Nullable
//    @BindView(R.id.edtSuffix)
//    var dialogSuffix: EditText? = null
//
//    @Nullable
//    @BindView(R.id.edtMin)
//    var dialogMin: EditText? = null
//
//    @Nullable
//    @BindView(R.id.edtMax)
//    var dialogMax: EditText? = null
    private var sharedPreferences: SharedPreferences? = null
    private var reader: BarcodeReader? = null
    private var dialog: Dialog? = null
    private var peripheral: Peripheral? = null
    private var mState = SymSettingState.NONE
    private var context: Context? = null
    private val barcodeListener: BarcodeReader.BarcodeListener = object :
        BarcodeReader.BarcodeListener {
        override fun onFirmware(res: RESULT, s: String) {
            Log.d(TAG, "onFirmware $res")
            log("Firmware : " + s)
        }

        override fun onScan(res: RESULT, data: BarcodeReader.ScanResult) {
            Log.d(TAG, "onScan $res")
            val scanResult: String
            scanResult = if (data == null) {
                "null"
            } else if (sharedPreferences.getBoolean(
                    SettingsActivity.KEY_SCAN_RESULT_DETAIL,
                    false
                )
            ) {
                fromScanResultToString(data)
            } else {
                data.toString()
            }
            log("$scanResult, $res")
            handler.postDelayed({ updateScanButton() }, 10)
        }

        override fun onOpened(res: RESULT) {
            Toast.makeText(getContext(), res.toString(), Toast.LENGTH_SHORT).show()
            updateSpinnerParam()
            updateOpenBtn()
        }

        override fun onParameterAvailable(res: RESULT, param: Parameter) {
            if (res != RESULT.OK) {
                log("Get parameter : $res")
            } else {
                log("Get parameter : $param")
            }
        }

        override fun onSymbolSettingAvailable(res: RESULT, setting: SymbolSetting) {
            if (mState == SymSettingState.SET) {
                showSetSymDialog(setting)
            } else {
                log("onSymbolSettingAvailable : " + res.toString() + ", " + setting.toString())
            }
        }

        override fun onAllSymbolSettingsAvailable(res: RESULT, list: Collection<SymbolSetting>) {
            log("onAllSymbolSettingsAvailable : " + res.toString() + ", " + list.size)
            for (s in list) {
                log(s.toString())
            }
        }

        override fun onSettingsSaved(res: RESULT) {
            Toast.makeText(getContext(), "Setting saved $res", Toast.LENGTH_SHORT).show()
        }
    }
    private val instanceListener: InstanceListener<BarcodeReader> =
        object : InstanceListener<BarcodeReader?> {
            override fun onCreated(instance: BarcodeReader) {
                Log.d(TAG, "onCreated $instance")
                reader = instance
                if (instance == null) {
                    enableView(false)
                    log("No reader available")
                } else {
                    power(true)
                }
            }

            override fun onDisposed(instance: BarcodeReader) {
                Log.d(TAG, "onDisposed $instance")
                reader = null
                enableView(false)
            }
        }
    private val powerListener: PowerListener = object : PowerListener {
        override fun onPowerUp(result: RESULT, peripheral: Peripheral) {
            if (RESULT.OK == result) {
                enableView(true)
            }
        }

        override fun onPowerDown(result: RESULT, peripheral: Peripheral) {
            if (RESULT.OK == result) {
                enableView(false)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBarcodeBinding.inflate(inflater, container, false)
        val view = binding.root
        return view
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    fun onViewCreated(@NonNull view: View?, @Nullable savedInstanceState: Bundle?) {
        ButterKnife.bind(this, view)
        context = getContext()
        binding.btnOpen.isEnabled = false //will be enabled with the camera permission
        txtLog.setMovementMethod(ScrollingMovementMethod())

        //Needed only for devices that uses HONEYWELL_UNDECODED barcode reader
        requestCameraPermission()
        super.onViewCreated(view, savedInstanceState)
    }

    private fun requestCameraPermission() {
        val context: Context = getContext()
        if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val permissionCheck: Int = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            )
            /*
            if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                btnOpen.setEnabled(true);
            } else {
                btnOpen.setEnabled(false);
                */requestPermissions(
                arrayOf<String>(Manifest.permission.CAMERA),
                MY_PERMISSIONS_REQUEST_CAMERA
            )
            //}
        }
    }

    fun onAttach(context: Context?) {
        Log.d(TAG, "onAttach")
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
        super.onAttach(context)
    }

    //@Override
    fun onRequestPermissionsResult(
        requestCode: Int, @NonNull permissions: Array<String?>?,
        @NonNull grantResults: IntArray
    ) {
        if (requestCode == MY_PERMISSIONS_REQUEST_CAMERA) {
            btnOpen!!.isEnabled = (grantResults.size > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED)
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    fun onStart() {
        Log.d(TAG, "onStart")
        // First things to do is to register to power event.
        PowerManager.get().registerListener(powerListener)
        // We are stopping the barcode service, otherwise we are not able to communicate with barcode reader because
        // it is already in used by the service
        BarcodeReader.ServiceManager.stopService(context)
        updateOpenBtn()
        // We are getting the reader here using the BarcodeFactory
        setUpReader()
        super.onStart()
    }

    fun onStop() {
        Log.d(TAG, "onStop")
        // First things to do is closing the reader.
        close()
        // Powering the reader down to save power
        power(false)
        // Starting barcode service so that service can respond to lateral buttons events
        BarcodeReader.ServiceManager.startService(context)
        // No need to handle power anymore, we are releasing resources.
        PowerManager.get().releaseAndUnregister()
        super.onStop()
    }

    fun onDestroy() {
        Log.d(TAG, "onDestroy")
        if (dialog != null) {
            dialog!!.dismiss()
        }
        super.onDestroy()
    }

    @OnClick(R.id.btnOpen)
    fun onOpen() {
        if (reader != null && reader.isOpened()) {
            close()
        } else {
            open()
        }
    }

    @OnClick(R.id.btnScan)
    fun onScan() {
        if (reader.isScanning()) {
            abortScan()
        } else {
            scan()
        }
    }

    @get:OnClick(R.id.btnFirm)
    val firmware: Unit
        get() {
            val res: RESULT = reader.getFirmware()
            showResError(res)
        }

    @get:OnClick(R.id.btnGetParam)
    val param: Unit
        get() {
            val type: ParamType = spinnerSetParam.getSelectedItem() as ParamType
            if (type != null) {
                val res: RESULT = reader.getParameter(type, checkGetParam.isChecked())
                showResError(res)
            }
        }

    @OnClick(R.id.btnSetParam)
    fun setParam() {
        val type: ParamType = spinnerSetParam.getSelectedItem() as ParamType
        val value: String = binding.txtSetParam.text.toString()
        if (type != null && !value.isEmpty()) {
            try {
                val `val` = value.toInt()
                val parameter = Parameter()
                parameter[type] = `val`
                val res: RESULT = reader.setParameter(parameter)
                showResError(res)
            } catch (e: Exception) {
                Toast.makeText(getContext(), "Wrong value format", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(getContext(), "nothing to set", Toast.LENGTH_SHORT).show()
        }
    }

    @get:OnClick(R.id.btnGetSym)
    val sym: Unit
        get() {
            val symName = spinnerGetSym.getSelectedItem() as String
            getSym(symName, SymSettingState.GET)
        }

    @get:OnClick(R.id.btnGetAllSym)
    val allSym: Unit
        get() {
            val res: RESULT = reader.getAllSymbolSettings(checkGetAllSym.isChecked())
            showResError(res)
        }

    @OnClick(R.id.btnSetSym)
    fun setSym() {
        val symName = spinnerSetSym.getSelectedItem() as String
        getSym(symName, SymSettingState.SET)
    }

    @OnClick(R.id.btnClear)
    fun clear() {
        txtLog.setText("")
    }

    private fun setUpReader() {
        //Reader is gotten from a factory
        val factory: BarcodeFactory = BarcodeFactory.get().setBarcodeListener(barcodeListener)
        // Baudrate - optional because default value should be good
        if (sharedPreferences.contains(SettingsActivity.KEY_BAUDRATE)) {
            val bdt: String = sharedPreferences.getString(SettingsActivity.KEY_BAUDRATE, "9600")
            factory.setBaudrate(bdt.toInt())
        }
        // Port - optional because default value should be good
        if (sharedPreferences.contains(SettingsActivity.KEY_PORT)) {
            factory.setPort(sharedPreferences.getString(SettingsActivity.KEY_PORT, ""))
        }
        // Type - optional because default value should be good.
        if (sharedPreferences.contains(SettingsActivity.KEY_TYPE)) {
            factory.setType(
                SettingsActivity.barcodeSettingToBarcodeType(
                    sharedPreferences.getString(
                        SettingsActivity.KEY_TYPE,
                        SettingsActivity.TYPE_NONE
                    )
                )
            )
        }
        // Override previous setting if connector is checked. Connector uses barcode service to handle barcode reader.
        // The advantage of that is that we do not need any particular permission to handle barcode reader. Service
        // is holding permission for us.
        if (sharedPreferences.getBoolean(SettingsActivity.KEY_USE_CONNECTOR, false)) {
            factory.setType(BarcodeReaderType.CONNECTOR)
        }
        // Init power - we are looking for the reader chosen by the factory to get the good peripheral to power up.
        peripheral = getPeripheralFromReaderFactory(factory)
        /*
        if(CpcOs.isIdPlatform()){
            factory.setSerial(new DirectSerial());
        }
        */
        // Launching the construction of barcode reader.
        if (!factory.build(getContext(), instanceListener)) {
            Toast.makeText(getContext(), "No reader available", Toast.LENGTH_SHORT).show()
            enableView(false)
        }
    }


    private fun setView() {
        with(binding) {
            spinnerSetParam.setOnClickListener {
                val type = spinnerSetParam.getSelectedItem() as ParamType
                val res: RESULT = reader?.getParameter(type, checkGetParam.isChecked()) ?: RESULT.NO_READER_FOUND
                showResError(res)
            }



        }
    }

    
    private fun enableView(enable: Boolean) {
        with(binding) {
            btnOpen.isEnabled = enable
            btnFirm.isEnabled = enable
            btnScan.isEnabled = enable
            btnGetParam.isEnabled = enable
            btnSetParam.isEnabled = enable
            btnGetSym.isEnabled = enable
            btnSetSym.isEnabled = enable
            txtSetParam.isEnabled = enable
            spinnerSetParam.isEnabled = enable
            spinnerGetParam.isEnabled = enable
            spinnerSetSym.isEnabled = enable
            spinnerGetSym.isEnabled = enable
        }
    }

    private fun enableDialogView(enable: Boolean) {
        dialogBinding.edtPrefix.isEnabled = enable
        dialogBinding.edtSuffix.isEnabled = enable
        dialogBinding.edtMin.isEnabled = enable
        dialogBinding.edtMax.isEnabled = enable
    }

    private fun open() {
        reader.open()
    }

    private fun close() {
        Log.d(TAG, "close")
        if (reader != null && reader.isOpened()) {
            reader.close()
        }
        updateOpenBtn()
        updateScanButton()
    }

    private fun showResError(res: RESULT) {
        if (res != RESULT.OK) {
            Toast.makeText(getContext(), res.toString(), Toast.LENGTH_SHORT).show()
        }
    }

    private fun getSym(symName: String?, state: SymSettingState) {
        if (symName != null) {
            val s = getSymbolByName(symName)
            if (s != null) {
                mState = state
                val res: RESULT = reader
                    .getSymbolSetting(s, checkGetSym.isChecked() && state == SymSettingState.GET)
                showResError(res)
            } else {
                Toast.makeText(getContext(), "No symbol found", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(getContext(), "No symbol selected", Toast.LENGTH_SHORT).show()
        }
    }

    private fun scan() {
        val res: RESULT = reader.scan()
        showResError(res)
        updateScanButton()
    }

    private fun abortScan() {
        val res: RESULT = reader.abortScan()
        showResError(res)
        updateScanButton()
    }

    private fun updateOpenBtn() {
        if (reader == null || !reader.isOpened()) {
            btnOpen!!.setText(R.string.open)
        } else {
            btnOpen!!.setText(R.string.close)
        }
    }

    private fun updateScanButton() {
        if (reader != null && reader.isScanning()) {
            btnScan!!.setText(R.string.abort_scan)
        } else {
            btnScan!!.setText(R.string.scan)
        }
    }

    private fun updateSpinnerParam() {
        val list: List<ParamType> = ArrayList<ParamType>(reader.getSupportedParameters())
        val adapter: ArrayAdapter<ParamType> = ArrayAdapter<ParamType>(
            getContext(),
            android.R.layout.simple_spinner_item,
            list
        )
        adapter.sort(java.util.Comparator<Any> { o1, o2 -> o1.toString().compareTo(o2.toString()) })
        spinnerSetParam.setAdapter(adapter)
        spinnerGetParam.setAdapter(adapter)
        val symbolNames: MutableList<String> = ArrayList()
        for (s in reader.getSupportedSymbols()) {
            symbolNames.add(s.name)
        }
        val symbolAdapter: ArrayAdapter<String> = ArrayAdapter<String>(
            getContext(),
            android.R.layout.simple_spinner_item,
            symbolNames
        )
        symbolAdapter.sort(java.util.Comparator<String> { o1, o2 -> o1.compareTo(o2) })
        spinnerGetSym.setAdapter(symbolAdapter)
        spinnerSetSym.setAdapter(symbolAdapter)
    }

    private fun log(s: CharSequence) {
        Log.i(TAG, s.toString())
        txtLog.append(s.toString() + "\n")
    }

    private fun getPeripheralFromReaderFactory(bf: BarcodeFactory): Peripheral? {
        if (CpcOs.isConeK()) {
            if (bf.getType() == BarcodeReaderType.OPTICON_MDI3100) {
                peripheral = ConePeripheral.BARCODE_OPTICON_MDI3100_GPIO
            } else if (bf.getType() == BarcodeReaderType.HONEYWELL_N6603_DECODED) {
                peripheral = ConePeripheral.BARCODE_HONEYWELL_N6603DECODED_GPIO
            }
        } else if (CpcOs.isIdPlatform()) {
            peripheral = IdPlatformPeripheral.BARCODE
        } else if (CpcOs.isCizi()) {
            peripheral = CiziPeripheral.BARCODE_OPTICON_MDI3100_GPIO
        }
        return peripheral
    }

    private fun power(b: Boolean) {
        val context: Context = getContext()
        if (context != null && peripheral != null) {
            PowerManager.get().power(context, peripheral, b)
        } else {
            //FIXME waiting for new version of CpcCore that provides default peripheral.
            powerListener.onPowerUp(RESULT.OK, peripheral)
        }
    }

    private fun getSymbolByName(name: String): Symbol? {
        for (s in reader.getSupportedSymbols()) {
            if (s.name == name) {
                return s
            }
        }
        return null
    }




    private fun createDialog() {

        val builder = AlertDialog.Builder(
            context!!
        )
        builder.setView(dialogBinding.root)

        dialogBinding.dialogTextView.setText("I am Dialog's TextView")

        return builder.create()
    }


    lateinit var dialogBinding: DialogBinding

    private fun showSetSymDialog(s: SymbolSetting) {

        dialogBinding = DialogBinding.inflate(LayoutInflater.from(context))

        val builder = AlertDialog.Builder(
            context!!
        )
            .setView(dialogBinding.root)
            .setTitle(s.symbol.name)
            .setNegativeButton(android.R.string.cancel, DialogInterface.OnClickListener { dialogInterface, i ->  })
            .setPositiveButton(android.R.string.ok, DialogInterface.OnClickListener {dialogInterface, i ->  configureSymbol(s)} )

        val d = builder.create()

        dialogBinding.dialogTextView.setText("I am Dialog's TextView")

        onDialogViewCreated(s)
        dialog = d

        dialog.show()
    }

    private fun onDialogViewCreated(setting: SymbolSetting?) {
        dialogBinding.switchSymEnable.setOnCheckedChangeListener { buttonView, isChecked ->
            enableDialogView(
                isChecked
            )
        }
        enableDialogView(dialogBinding.switchSymEnable.isChecked)
        if (setting != null) {
            dialogBinding.switchSymEnable.isChecked = setting.isEnabled
            dialogBinding.edtPrefix.setText(CpcBytes.byteArrayToUtf8String(setting.prefix))
            dialogBinding.edtSuffix.setText(CpcBytes.byteArrayToUtf8String(setting.suffix))
            dialogBinding.edtMin.setText(String.format(Locale.US, "%d", setting.min))
            dialogBinding.edtMax.setText(String.format(Locale.US, "%d", setting.max))
        }
    }

    private fun configureSymbol(current: SymbolSetting) {
        val diff = SymbolSettingDiff()
        diff.set(SettingParam.ENABLE, dialogBinding.switchSymEnable.isChecked)
        diff.set(SettingParam.PREFIX, dialogBinding.edtPrefix.text.toString().toByteArray())
        diff.set(SettingParam.SUFFIX, dialogBinding.edtSuffix.text.toString().toByteArray())
        try {
            diff.set(SettingParam.MIN, dialogBinding.edtMin.text.toString().toInt())
        } catch (ignore: NumberFormatException) {
        }
        try {
            diff.set(SettingParam.MAX, dialogBinding.edtMax.text.toString().toInt())
        } catch (ignore: NumberFormatException) {
        }
        val res: RESULT = reader.setSymbolSetting(current.symbol, diff)
        showResError(res)
    }

    private fun fromScanResultToString(data: BarcodeReader.ScanResult): String {
        return """
            ScanResult {
            ascii: |${data.dataToString()}|
            utf8: |${CpcBytes.byteArrayToUtf8String(data.data)}|
            hex: |${CpcBytes.byteArrayToString(data.data)}|
            ${data.symbol}
            }
            """.trimIndent()
    }

    // ********** Instance Listener ********** //
    private enum class SymSettingState {
        NONE,
        SET,
        GET
    }

    companion object {
        private const val TAG = "BarcodeFragment"
        private const val MY_PERMISSIONS_REQUEST_CAMERA = 42
    }


}
