// Package bridge adapts the official Tesla command SDK to Android's BLE GATT.
package bridge

import (
 "context"
 "crypto/ecdh"
 "crypto/rand"
 "errors"
 "fmt"
 "sync"
 "time"

 "github.com/teslamotors/vehicle-command/pkg/connector"
 "github.com/teslamotors/vehicle-command/pkg/protocol"
 "github.com/teslamotors/vehicle-command/pkg/protocol/protobuf/vcsec"
 "github.com/teslamotors/vehicle-command/pkg/vehicle"
)

type Transport interface{ Write(data []byte) error }

type link struct {
 vin string
 tx Transport
 rx chan []byte
 done chan struct{}
 once sync.Once
}
func (l *link) VIN() string { return l.vin }
func (l *link) Receive() <-chan []byte { return l.rx }
func (l *link) Close() { l.once.Do(func() { close(l.done) }) }
func (l *link) PreferredAuthMethod() connector.AuthMethod { return connector.AuthMethodGCM }
func (l *link) RetryInterval() time.Duration { return time.Second }
func (l *link) AllowedLatency() time.Duration { return 5 * time.Second }
func (l *link) Send(ctx context.Context, data []byte) error {
 select {
 case <-ctx.Done(): return ctx.Err()
 case <-l.done: return errors.New("BLE closed")
 default:
 }
 return l.tx.Write(data)
}
var _ connector.Connector = (*link)(nil)

func GenerateKey() ([]byte, error) {
 k,e:=ecdh.P256().GenerateKey(rand.Reader)
 if e!=nil{return nil,e}
 return k.Bytes(),nil
}
type Client struct {
 l *link
 car *vehicle.Vehicle
 pub *ecdh.PublicKey
 mu sync.Mutex
 connected bool
 session bool
 closed bool
}
func NewClient(vin string,secret []byte,tx Transport)(*Client,error){
 k,e:=ecdh.P256().NewPrivateKey(secret)
 if e!=nil{return nil,e}
 native:=protocol.UnmarshalECDHPrivateKey(secret)
 if native==nil{return nil,errors.New("invalid private key")}
 l:=&link{vin:vin,tx:tx,rx:make(chan []byte,64),done:make(chan struct{})}
 car,e:=vehicle.NewVehicle(l,native,nil)
 if e!=nil{return nil,e}
 return &Client{l:l,car:car,pub:k.PublicKey()},nil
}
func(c *Client) Feed(data []byte){
 b:=append([]byte(nil),data...)
 select{case <-c.l.done:case c.l.rx<-b:default:c.l.Close()}
}
func(c *Client) Close(){
 c.mu.Lock();defer c.mu.Unlock()
 if !c.closed{c.closed=true;if c.connected{c.car.Disconnect()}else{c.l.Close()}}
}
func(c *Client) Run(action string)(string,error){
 c.mu.Lock();defer c.mu.Unlock()
 if c.closed{return "",errors.New("client closed")}
 ctx,cancel:=context.WithTimeout(context.Background(),20*time.Second);defer cancel()
 if !c.connected{if e:=c.car.Connect(ctx);e!=nil{return "",e};c.connected=true}
 if action=="pair"{
  e:=c.car.SendAddKeyRequest(ctx,c.pub,false,vcsec.KeyFormFactor_KEY_FORM_FACTOR_ANDROID_DEVICE)
  if e!=nil{return "",e}
  return "Request sent; approve with original card and car screen",nil
 }
 if !c.session{
  if e:=c.car.StartSession(ctx,[]protocol.Domain{protocol.DomainVCSEC});e!=nil{return "",e}
  c.session=true
 }
 var e error
 switch action{
 case "verify":return "OK",nil
 case "status":
  st,err:=c.car.BodyControllerState(ctx)
  if err!=nil{return "",err}
  if st==nil{return "UNKNOWN",nil}
  if st.GetUserPresence()!=vcsec.UserPresence_E_VEHICLE_USER_PRESENCE_NOT_PRESENT{return "OCCUPIED_OR_UNKNOWN",nil}
  if st.GetVehicleLockState()==vcsec.VehicleLockState_E_VEHICLELOCKSTATE_LOCKED{return "LOCKED_EMPTY",nil}
  cs:=st.GetClosureStatuses()
  if cs==nil{return "UNKNOWN",nil}
  closed:=vcsec.ClosureState_E_CLOSURESTATE_CLOSED
  if cs.GetFrontDriverDoor()!=closed||cs.GetFrontPassengerDoor()!=closed||cs.GetRearDriverDoor()!=closed||cs.GetRearPassengerDoor()!=closed||cs.GetRearTrunk()!=closed||cs.GetFrontTrunk()!=closed{return "OPEN",nil}
  if st.GetVehicleLockState()==vcsec.VehicleLockState_E_VEHICLELOCKSTATE_UNLOCKED{return "UNLOCKED_EMPTY_CLOSED",nil}
  return "UNKNOWN",nil
 case "lock":e=c.car.Lock(ctx)
 case "unlock":e=c.car.Unlock(ctx)
 case "drive":e=c.car.RemoteDrive(ctx)
 case "frunk":e=c.car.OpenFrunk(ctx)
 case "trunk":e=c.car.OpenTrunk(ctx)
 case "charge":e=c.car.OpenChargePort(ctx)
 case "wake":e=c.car.Wakeup(ctx)
 default:return "",fmt.Errorf("unknown action %q",action)
 }
 if e!=nil{c.session=false;return "",e}
 return "OK",nil
}
