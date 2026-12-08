package fr.coppernic.sample.barcode;

import android.Manifest;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.preference.PreferenceManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.core.content.ContextCompat;
import android.text.method.ScrollingMovementMethod;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import fr.coppernic.sample.barcode.databinding.DialogBinding;
import fr.coppernic.sample.barcode.databinding.FragmentBarcodeBinding;
import fr.coppernic.sample.barcode.preferences.SettingsActivity;
import fr.coppernic.sdk.barcode.BarcodeFactory;
import fr.coppernic.sdk.barcode.BarcodeReader;
import fr.coppernic.sdk.barcode.BarcodeReader.BarcodeListener;
import fr.coppernic.sdk.barcode.ScanResult;
import fr.coppernic.sdk.barcode.BarcodeReaderType;
import fr.coppernic.sdk.barcode.Symbol;
import fr.coppernic.sdk.barcode.SymbolSetting;
import fr.coppernic.sdk.barcode.SymbolSetting.SettingParam;
import fr.coppernic.sdk.barcode.SymbolSettingDiff;
import fr.coppernic.sdk.barcode.core.Parameter;
import fr.coppernic.sdk.barcode.core.Parameter.ParamType;
import fr.coppernic.sdk.power.PowerManager;
import fr.coppernic.sdk.power.api.PowerListener;
import fr.coppernic.sdk.power.api.peripheral.Peripheral;
import fr.coppernic.sdk.power.impl.idplatform.IdPlatformPeripheral;
import fr.coppernic.sdk.utils.core.CpcBytes;
import fr.coppernic.sdk.utils.core.CpcResult.RESULT;
import fr.coppernic.sdk.utils.helpers.CpcOs;
import fr.coppernic.sdk.utils.io.InstanceListener;

/**
 * A placeholder fragment containing a simple view.
 */
public class BarcodeFragment extends Fragment {

    private static final String TAG = "BarcodeFragment";
    private static final int MY_PERMISSIONS_REQUEST_CAMERA = 42;
    private final Handler handler = new Handler();
    Button btnOpen;
    Button btnFirm;
    Button btnScan;
    Button btnGetParam;
    Button btnSetParam;
    Button btnGetSym;
    Button btnSetSym;
    EditText edtSetParam;
    Spinner spinnerSetParam;
    Spinner spinnerGetParam;
    Spinner spinnerGetSym;
    Spinner spinnerSetSym;
    CheckBox checkGetParam;
    TextView txtLog;
    CheckBox checkGetSym;
    CheckBox checkGetAllSym;
    @Nullable
    Switch dialogSwitch;
    @Nullable
    EditText dialogPrefix;
    @Nullable
    EditText dialogSuffix;
    @Nullable
    EditText dialogMin;
    @Nullable
    EditText dialogMax;
    private SharedPreferences sharedPreferences;
    private BarcodeReader reader;
    private Dialog dialog;
    private Peripheral peripheral = null;
    private SymSettingState mState = SymSettingState.NONE;
    private Context context;
    private final BarcodeListener barcodeListener = new BarcodeListener() {

        @Override
        public void onFirmware(RESULT res, String s) {
            Log.d(TAG, "onFirmware " + res);
            log("Firmware : " + (s == null ? "null" : s));
        }

        @Override
        public void onScan(RESULT res, ScanResult data) {
            Log.d(TAG, "onScan " + res);
            String scanResult;
            if (data == null) {
                scanResult = "null";
            } else if (sharedPreferences.getBoolean(SettingsActivity.KEY_SCAN_RESULT_DETAIL, false)) {
                scanResult = fromScanResultToString(data);
            } else {
                scanResult = data.toString();
            }
            log(scanResult + ", " + res);

            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    updateScanButton();
                }
            }, 10);
        }

        @Override
        public void onOpened(RESULT res) {
            Toast.makeText(getContext(), res.toString(), Toast.LENGTH_SHORT).show();
            updateSpinnerParam();
            updateOpenBtn();
        }

        @Override
        public void onParameterAvailable(RESULT res, Parameter param) {
            if (res != RESULT.OK) {
                log("Get parameter : " + res);
            } else {
                log("Get parameter : " + param);
            }
        }

        @Override
        public void onSymbolSettingAvailable(RESULT res, SymbolSetting setting) {
            if (mState == SymSettingState.SET) {
                showSetSymDialog(setting);
            } else {
                log("onSymbolSettingAvailable : " + res.toString() + ", " + setting.toString());
            }
        }

        @Override
        public void onAllSymbolSettingsAvailable(RESULT res, Collection<SymbolSetting> list) {
            log("onAllSymbolSettingsAvailable : " + res.toString() + ", " + list.size());
            for (SymbolSetting s : list) {
                log(s.toString());
            }
        }

        @Override
        public void onSettingsSaved(RESULT res) {
            Toast.makeText(getContext(), "Setting saved " + res, Toast.LENGTH_SHORT).show();
        }

    };
    private final InstanceListener<BarcodeReader> instanceListener = new InstanceListener<BarcodeReader>() {

        @Override
        public void onCreated(BarcodeReader instance) {
            Log.d(TAG, "onCreated " + instance);
            reader = instance;
            if (instance == null) {
                enableView(false);
                log("No reader available");
            } else {
                power(true);
            }
        }

        @Override
        public void onDisposed(BarcodeReader instance) {
            Log.d(TAG, "onDisposed " + instance);
            reader = null;
            enableView(false);
        }

    };
    private final PowerListener powerListener = new PowerListener() {
        @Override
        public void onPowerUp(RESULT result, Peripheral peripheral) {
            if(RESULT.OK == result) {
                enableView(true);
            }
        }

        @Override
        public void onPowerDown(RESULT result, Peripheral peripheral) {
            if(RESULT.OK == result) {
                enableView(false);
            }
        }
    };

    public BarcodeFragment() {
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        FragmentBarcodeBinding binding = FragmentBarcodeBinding.inflate(inflater, container, false);
        bindViews(binding);
        return binding.getRoot();
    }

    private void bindViews(FragmentBarcodeBinding binding) {
        btnOpen = binding.btnOpen;
        btnFirm = binding.btnFirm;
        btnScan = binding.btnScan;
        btnGetParam = binding.btnGetParam;
        btnSetParam = binding.btnSetParam;
        btnGetSym = binding.btnGetSym;
        btnSetSym = binding.btnSetSym;
        edtSetParam = binding.txtSetParam;
        spinnerSetParam = binding.spinnerSetParam;
        spinnerGetParam = binding.spinnerGetParam;
        spinnerGetSym = binding.spinnerGetSym;
        spinnerSetSym = binding.spinnerSetSym;
        checkGetParam = binding.checkGetParam;
        txtLog = binding.txtLog;
        checkGetSym = binding.checkGetSym;
        checkGetAllSym = binding.checkReloadAll;

        btnOpen.setOnClickListener(v -> onOpen());
        btnScan.setOnClickListener(v -> onScan());
        btnFirm.setOnClickListener(v -> getFirmware());
        btnGetParam.setOnClickListener(v -> getParam());
        btnSetParam.setOnClickListener(v -> setParam());
        btnGetSym.setOnClickListener(v -> getSym());
        btnSetSym.setOnClickListener(v -> setSym());
        binding.btnGetAllSym.setOnClickListener(v -> getAllSym());
        binding.btnClear.setOnClickListener(v -> clear());
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        context = getContext();

        btnOpen.setEnabled(false); //will be enabled with the camera permission
        txtLog.setMovementMethod(new ScrollingMovementMethod());

        //Needed only for devices that uses HONEYWELL_UNDECODED barcode reader
        requestCameraPermission();

        super.onViewCreated(view, savedInstanceState);
    }

    private void requestCameraPermission(){
        Context context = getContext();
        if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int permissionCheck = ContextCompat.checkSelfPermission(context,
                                                                    Manifest.permission.CAMERA);
            /*
            if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                btnOpen.setEnabled(true);
            } else {
                btnOpen.setEnabled(false);
                */
            requestPermissions(new String[]{Manifest.permission.CAMERA},
                               MY_PERMISSIONS_REQUEST_CAMERA);
            //}
        }
    }

    @Override
    public void onAttach(Context context) {
        Log.d(TAG, "onAttach");
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        super.onAttach(context);
    }

    //@Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        if (requestCode == MY_PERMISSIONS_REQUEST_CAMERA) {
            if (grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                btnOpen.setEnabled(true);
            } else {
                btnOpen.setEnabled(false);
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    @Override
    public void onStart() {
        Log.d(TAG, "onStart");
        // First things to do is to register to power event.
        PowerManager.get().registerListener(powerListener);
        // We are stopping the barcode service, otherwise we are not able to communicate with barcode reader because
        // it is already in used by the service
        BarcodeReader.ServiceManager.stopService(context);
        updateOpenBtn();
        // We are getting the reader here using the BarcodeFactory
        setUpReader();
        super.onStart();
    }

    @Override
    public void onStop() {
        Log.d(TAG, "onStop");
        // First things to do is closing the reader.
        close();
        // Powering the reader down to save power
        power(false);
        // Starting barcode service so that service can respond to lateral buttons events
        BarcodeReader.ServiceManager.startService(context);
        // No need to handle power anymore, we are releasing resources.
        PowerManager.get().releaseAndUnregister();
        super.onStop();
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "onDestroy");
        if (dialog != null) {
            dialog.dismiss();
        }
        super.onDestroy();
    }

    void onOpen() {
        if (reader != null && reader.isOpened()) {
            close();
        } else {
            open();
        }
    }

    void onScan() {
        if (reader.isScanning()) {
            abortScan();
        } else {
            scan();
        }
    }

    void getFirmware() {
        RESULT res = reader.getFirmware();
        showResError(res);
    }

    void getParam() {
        ParamType type = (ParamType) spinnerSetParam.getSelectedItem();
        if (type != null) {
            RESULT res = reader.getParameter(type, checkGetParam.isChecked());
            showResError(res);
        }
    }

    void setParam() {
        ParamType type = (ParamType) spinnerSetParam.getSelectedItem();
        String value = edtSetParam.getText().toString();
        if (type != null && !value.isEmpty()) {
            try {
                int val = Integer.parseInt(value);
                Parameter parameter = new Parameter();
                parameter.set(type, val);
                RESULT res = reader.setParameter(parameter);
                showResError(res);
            } catch (Exception e) {
                Toast.makeText(getContext(), "Wrong value format", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(getContext(), "nothing to set", Toast.LENGTH_SHORT).show();
        }
    }

    void getSym() {
        String symName = (String) spinnerGetSym.getSelectedItem();
        getSym(symName, SymSettingState.GET);
    }

    void getAllSym() {
        RESULT res = reader.getAllSymbolSettings(checkGetAllSym.isChecked());
        showResError(res);
    }

    void setSym() {
        String symName = (String) spinnerSetSym.getSelectedItem();
        getSym(symName, SymSettingState.SET);
    }

    void clear() {
        txtLog.setText("");
    }

    private void setUpReader() {
        //Reader is gotten from a factory
        BarcodeFactory factory = BarcodeFactory.get().setBarcodeListener(barcodeListener);
        // Baudrate - optional because default value should be good
        if (sharedPreferences.contains(SettingsActivity.KEY_BAUDRATE)) {
            String bdt = sharedPreferences.getString(SettingsActivity.KEY_BAUDRATE, "9600");
            factory.setBaudrate(Integer.parseInt(bdt));
        }
        // Port - optional because default value should be good
        if (sharedPreferences.contains(SettingsActivity.KEY_PORT)) {
            factory.setPort(sharedPreferences.getString(SettingsActivity.KEY_PORT, ""));
        }
        // Type - optional because default value should be good.
        if (sharedPreferences.contains(SettingsActivity.KEY_TYPE)) {
            factory.setType(SettingsActivity.barcodeSettingToBarcodeType(
                sharedPreferences.getString(SettingsActivity.KEY_TYPE,
                                            SettingsActivity.TYPE_NONE)));
        }
        // Override previous setting if connector is checked. Connector uses barcode service to handle barcode reader.
        // The advantage of that is that we do not need any particular permission to handle barcode reader. Service
        // is holding permission for us. Enabled by default: on Access Android 14, direct access needs the system uid.
        if (sharedPreferences.getBoolean(SettingsActivity.KEY_USE_CONNECTOR, true)) {
            factory.setType(BarcodeReaderType.CONNECTOR);
        }
        // Init power - we are looking for the reader chosen by the factory to get the good peripheral to power up.
        peripheral = getPeripheralFromReaderFactory(factory);
        /*
        if(CpcOs.isIdPlatform()){
            factory.setSerial(new DirectSerial());
        }
        */
        // Launching the construction of barcode reader.
        if (!factory.build(getContext(), instanceListener)) {
            Toast.makeText(getContext(), "No reader available", Toast.LENGTH_SHORT).show();
            enableView(false);
        }
    }

    private void enableView(boolean enable) {
        btnOpen.setEnabled(enable);
        btnFirm.setEnabled(enable);
        btnScan.setEnabled(enable);
        btnGetParam.setEnabled(enable);
        btnSetParam.setEnabled(enable);
        btnGetSym.setEnabled(enable);
        btnSetSym.setEnabled(enable);
        edtSetParam.setEnabled(enable);
        spinnerSetParam.setEnabled(enable);
        spinnerGetParam.setEnabled(enable);
        spinnerSetSym.setEnabled(enable);
        spinnerGetSym.setEnabled(enable);
    }

    private void enableDialogView(boolean enable) {
        if(dialogPrefix != null && dialogSuffix != null && dialogMin != null && dialogMax != null) {
            dialogPrefix.setEnabled(enable);
            dialogSuffix.setEnabled(enable);
            dialogMin.setEnabled(enable);
            dialogMax.setEnabled(enable);
        }
    }

    private void open() {
        reader.open();
    }

    private void close() {
        Log.d(TAG, "close");
        if (reader != null && reader.isOpened()) {
            reader.close();
        }
        updateOpenBtn();
        updateScanButton();
    }

    private void showResError(RESULT res) {
        if (res != RESULT.OK) {
            Toast.makeText(getContext(), res.toString(), Toast.LENGTH_SHORT).show();
        }
    }

    private void getSym(String symName, SymSettingState state) {
        if (symName != null) {
            Symbol s = getSymbolByName(symName);
            if (s != null) {
                mState = state;
                RESULT res = reader
                    .getSymbolSetting(s, checkGetSym.isChecked() && state == SymSettingState.GET);
                showResError(res);
            } else {
                Toast.makeText(getContext(), "No symbol found", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(getContext(), "No symbol selected", Toast.LENGTH_SHORT).show();
        }
    }

    private void scan() {
        RESULT res = reader.scan();
        showResError(res);
        updateScanButton();
    }

    private void abortScan() {
        RESULT res = reader.abortScan();
        showResError(res);
        updateScanButton();
    }

    private void updateOpenBtn() {
        if (reader == null || !reader.isOpened()) {
            btnOpen.setText(R.string.open);
        } else {
            btnOpen.setText(R.string.close);
        }
    }

    private void updateScanButton() {
        if (reader != null && reader.isScanning()) {
            btnScan.setText(R.string.abort_scan);
        } else {
            btnScan.setText(R.string.scan);
        }
    }

    private void updateSpinnerParam() {
        List<ParamType> list = new ArrayList<>(reader.getSupportedParameters());
        ArrayAdapter<ParamType> adapter = new ArrayAdapter<>(getContext(),
                                                             android.R.layout.simple_spinner_item,
                                                             list);
        adapter.sort(new Comparator<ParamType>() {
            @Override
            public int compare(ParamType o1, ParamType o2) {
                return o1.toString().compareTo(o2.toString());
            }
        });
        spinnerSetParam.setAdapter(adapter);
        spinnerGetParam.setAdapter(adapter);

        List<String> symbolNames = new ArrayList<>();
        for (Symbol s : reader.getSupportedSymbols()) {
            symbolNames.add(s.getName());
        }
        ArrayAdapter<String> symbolAdapter = new ArrayAdapter<>(getContext(),
                                                                android.R.layout.simple_spinner_item,
                                                                symbolNames);
        symbolAdapter.sort(new Comparator<String>() {
            @Override
            public int compare(String o1, String o2) {
                return o1.compareTo(o2);
            }
        });
        spinnerGetSym.setAdapter(symbolAdapter);
        spinnerSetSym.setAdapter(symbolAdapter);
    }

    private void log(CharSequence s) {
        Log.i(TAG, s.toString());
        txtLog.append(s + "\n");
    }

    private Peripheral getPeripheralFromReaderFactory(BarcodeFactory bf){
        if (CpcOs.isIdPlatform()){
            peripheral = IdPlatformPeripheral.BARCODE;
        }
        // CpcCore has no barcode peripheral for Access: power() then only enables the views.
        return peripheral;
    }

    private void power(boolean b) {
        Context context = getContext();
        if(context != null && peripheral != null) {
            PowerManager.get().power(context, peripheral, b);
        } else {
            //FIXME waiting for new version of CpcCore that provides default peripheral.
            powerListener.onPowerUp(RESULT.OK, peripheral);
        }
    }

    private Symbol getSymbolByName(String name) {
        for (Symbol s : reader.getSupportedSymbols()) {
            if (s.getName().equals(name)) {
                return s;
            }
        }
        return null;
    }

    private void showSetSymDialog(final SymbolSetting s) {
        DialogBinding dialogBinding = DialogBinding.inflate(getLayoutInflater());
        onDialogViewCreated(dialogBinding, s);
        dialog = new AlertDialog.Builder(requireContext())
            .setTitle(s.getSymbol().getName())
            .setView(dialogBinding.getRoot())
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok, (d, which) -> configureSymbol(s))
            .create();
        dialog.show();
    }

    private void onDialogViewCreated(DialogBinding dialogBinding, SymbolSetting setting) {
        dialogSwitch = dialogBinding.switchSymEnable;
        dialogPrefix = dialogBinding.edtPrefix;
        dialogSuffix = dialogBinding.edtSuffix;
        dialogMin = dialogBinding.edtMin;
        dialogMax = dialogBinding.edtMax;
        dialogSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                enableDialogView(isChecked);
            }
        });
        enableDialogView(dialogSwitch.isChecked());

        if (setting != null) {
            dialogSwitch.setChecked(setting.isEnabled());
            dialogPrefix.setText(CpcBytes.byteArrayToUtf8String(setting.getPrefix()));
            dialogSuffix.setText(CpcBytes.byteArrayToUtf8String(setting.getSuffix()));
            dialogMin.setText(String.format(Locale.US, "%d", setting.getMin()));
            dialogMax.setText(String.format(Locale.US, "%d", setting.getMax()));
        }
    }

    private void configureSymbol(SymbolSetting current) {
        SymbolSettingDiff diff = new SymbolSettingDiff();
        diff.set(SettingParam.ENABLE, dialogSwitch.isChecked());
        diff.set(SettingParam.PREFIX, dialogPrefix.getText().toString().getBytes());
        diff.set(SettingParam.SUFFIX, dialogSuffix.getText().toString().getBytes());

        try {
            diff.set(SettingParam.MIN, Integer.parseInt(dialogMin.getText().toString()));
        } catch (NumberFormatException ignore) {

        }
        try {
            diff.set(SettingParam.MAX, Integer.parseInt(dialogMax.getText().toString()));
        } catch (NumberFormatException ignore) {

        }
        RESULT res = reader.setSymbolSetting(current.getSymbol(), diff);
        showResError(res);
    }

    private String fromScanResultToString(ScanResult data) {
        return "ScanResult {\n" +
               "ascii: |" + data.dataToString() + "|\n" +
               "utf8: |" + CpcBytes.byteArrayToUtf8String(data.data) + "|\n" +
               "hex: |" + CpcBytes.byteArrayToString(data.data) + "|\n" +
               data.symbol + "\n" +
               "}";
    }

    // ********** Instance Listener ********** //

    private enum SymSettingState {
        NONE,
        SET,
        GET,
    }
}
